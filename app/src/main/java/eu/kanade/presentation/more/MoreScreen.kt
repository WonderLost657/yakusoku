package eu.kanade.presentation.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.ui.MediaMode
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.more.settings.screen.SettingsAdvancedScreen
import eu.kanade.presentation.more.settings.screen.SettingsAppearanceScreen
import eu.kanade.presentation.more.settings.screen.SettingsBrowseScreen
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.more.settings.screen.SettingsLibraryScreen
import eu.kanade.presentation.more.settings.screen.SettingsReaderScreen
import eu.kanade.presentation.more.settings.screen.SettingsSearchScreen
import eu.kanade.presentation.more.settings.screen.SettingsSecurityScreen
import eu.kanade.presentation.more.settings.screen.SettingsTrackingScreen
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import eu.kanade.presentation.more.settings.screen.account.LocalProfileAvatar
import eu.kanade.presentation.more.settings.screen.account.ProfileTransferScreen
import eu.kanade.presentation.more.settings.screen.account.SettingsActionRow
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.more.updater.YakusokuUpdateBanner
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalFloatingPillPadding
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.tachiyomi.data.profile.LocalProfilePreferences
import eu.kanade.tachiyomi.data.updater.AppUpdateChecker
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.more.NewUpdateScreen
import eu.kanade.tachiyomi.ui.setting.PlayerSettingsScreen
import eu.kanade.tachiyomi.ui.stats.StatsTab
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun MoreScreen() {
    val navigator = LocalNavigator.currentOrThrow
    val profilePreferences = remember { Injekt.get<LocalProfilePreferences>() }
    val uiPreferences = remember { Injekt.get<UiPreferences>() }
    val profileNamePref = remember(profilePreferences) { profilePreferences.profileName() }
    val rawProfileName by profileNamePref.changes().collectAsState(initial = profileNamePref.get())
    val displayName = rawProfileName.trim().ifBlank { LocalProfilePreferences.DEFAULT_PROFILE_NAME }
    val mediaMode by uiPreferences.mediaMode().changes().collectAsState(initial = uiPreferences.mediaMode().get())
    val availableUpdate by AppUpdateChecker.availableUpdate.collectAsState()
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val maxWidth = recommendedContentMaxWidth()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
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
                    .padding(
                        start = CinematicTokens.OuterMarginPhone,
                        end = 4.dp,
                        top = 6.dp,
                        bottom = 6.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "You",
                    style = CinematicTokens.ScreenHeadingStyle.copy(color = CinematicTokens.TextPrimary),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { navigator.push(SettingsSearchScreen()) },
                    modifier = Modifier.sizeIn(
                        minWidth = CinematicTokens.ControlTouchTarget,
                        minHeight = CinematicTokens.ControlTouchTarget,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(MR.strings.action_search),
                        tint = CinematicTokens.TextPrimary,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 24.dp + LocalFloatingPillPadding.current,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                availableUpdate?.let { release ->
                    item(key = "app_update_banner") {
                        YakusokuUpdateBanner(
                            versionName = release.version,
                            onClick = {
                                navigator.push(
                                    NewUpdateScreen(
                                        versionName = release.version,
                                        changelogInfo = release.info,
                                        releaseLink = release.releaseLink,
                                        downloadLink = release.downloadLink,
                                        publishedAt = release.publishedAt,
                                    ),
                                )
                            },
                        )
                    }
                }

                item(key = "profile_card") {
                    Surface(
                        shape = shapes.groupedSurface,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.divider),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .cinematicCardAction(
                                "Local profile, export or import",
                                { navigator.push(ProfileTransferScreen()) },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            LocalProfileAvatar(56.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = displayName,
                                    style = CinematicTokens.AnimeTitleMediumStyle,
                                    color = CinematicTokens.TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Local profile · Tap to export or import",
                                    style = CinematicTokens.BodySmallStyle,
                                    color = CinematicTokens.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = colors.accent,
                            )
                        }
                    }
                }

                item(key = "group_activity_taste") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        YouSectionHeader("Activity & Taste")
                        SettingsGroup {
                            SettingsActionRow(
                                title = "History",
                                description = "Recently watched episodes and read chapters",
                                icon = Icons.Outlined.History,
                                onClick = {
                                    navigator.push(
                                        UnifiedHistoryScreen(
                                            initialIsManga =
                                            mediaMode == MediaMode.MANGA,
                                        ),
                                    )
                                },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = "Statistics",
                                description = "Watch time, chapters read, and library overview",
                                icon = Icons.Outlined.BarChart,
                                onClick = { navigator.push(StatsTab) },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = "Personalization",
                                description = "Anime and manga preferences, audio language, and taste controls",
                                icon = Icons.Outlined.Tune,
                                onClick = { navigator.push(PersonalizationSettingsScreen) },
                            )
                        }
                    }
                }

                item(key = "group_viewing_reading") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        YouSectionHeader("Viewing & Reading")
                        SettingsGroup {
                            SettingsActionRow(
                                title = "Tracking",
                                description = "Connect accounts and choose your active tracker",
                                icon = Icons.Outlined.TrackChanges,
                                onClick = { navigator.push(SettingsTrackingScreen) },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = "Extensions",
                                description = "Installed providers, repositories and sources",
                                icon = Icons.Outlined.Extension,
                                onClick = {
                                    navigator.push(ExtensionHubScreen(startManga = mediaMode == MediaMode.MANGA))
                                },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = "Library",
                                description = "Categories and library updates",
                                icon = Icons.Outlined.VideoLibrary,
                                onClick = { navigator.push(SettingsLibraryScreen) },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = "Discovery",
                                description = "Source and browse preferences",
                                icon = Icons.Outlined.Explore,
                                onClick = { navigator.push(SettingsBrowseScreen) },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = "Player",
                                description = "Video playback, gestures, audio, and subtitles",
                                icon = Icons.Outlined.PlayCircleOutline,
                                onClick = { navigator.push(PlayerSettingsScreen(mainSettings = false)) },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = "Reading",
                                description = "Reader layout, navigation, and gestures",
                                icon = Icons.Outlined.Book,
                                onClick = { navigator.push(SettingsReaderScreen) },
                            )
                        }
                    }
                }

                item(key = "group_app_data") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        YouSectionHeader("App & Data")
                        SettingsGroup {
                            SettingsActionRow(
                                title = stringResource(MR.strings.pref_category_appearance),
                                description = "Theme, colors and display",
                                icon = Icons.Outlined.Palette,
                                onClick = { navigator.push(SettingsAppearanceScreen) },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = "Backup and restore",
                                description = "Library backups and storage",
                                icon = Icons.Outlined.Storage,
                                onClick = { navigator.push(SettingsDataScreen) },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = stringResource(MR.strings.pref_category_security),
                                description = "App lock and privacy controls",
                                icon = Icons.Outlined.Shield,
                                onClick = { navigator.push(SettingsSecurityScreen) },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = stringResource(MR.strings.pref_category_advanced),
                                description = "Cache, network, and troubleshooting",
                                icon = Icons.Outlined.Code,
                                onClick = { navigator.push(SettingsAdvancedScreen) },
                            )
                            SettingsRowDivider()
                            SettingsActionRow(
                                title = stringResource(MR.strings.pref_category_about),
                                description = "Version, licenses and project",
                                icon = Icons.Outlined.Info,
                                onClick = { navigator.push(AboutScreen) },
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun YouSectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        style = CinematicTokens.OverlineStyle,
        color = CinematicTheme.colors.accent,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}
