package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import eu.kanade.presentation.more.settings.screen.account.LocalProfileAvatar
import eu.kanade.presentation.more.settings.screen.account.ProfileTransferScreen
import eu.kanade.presentation.more.settings.screen.account.SettingsActionRow
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.profile.LocalProfilePreferences
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import kotlinx.collections.immutable.persistentListOf
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object SettingsMainScreen : Screen() {
    @Composable override fun Content() = Content(false)

    @Composable fun Content(twoPane: Boolean) {
        val navigator = LocalNavigator.currentOrThrow
        val back = LocalBackPress.current
        val profilePreferences = remember { Injekt.get<LocalProfilePreferences>() }
        val profileNamePref = remember(profilePreferences) { profilePreferences.profileName() }
        val rawName by profileNamePref.changes().collectAsState(initial = profileNamePref.get())
        val profileName = rawName.trim().ifBlank { LocalProfilePreferences.DEFAULT_PROFILE_NAME }
        fun open(screen: cafe.adriel.voyager.core.screen.Screen) {
            if (twoPane) navigator.replaceAll(screen) else navigator.push(screen)
        }
        Scaffold(
            containerColor = CinematicTokens.Canvas,
            topBar = { behavior ->
                AppBar(
                    title = stringResource(MR.strings.label_settings),
                    navigateUp = back,
                    scrollBehavior = behavior,
                    actions = {
                        AppBarActions(
                            persistentListOf(
                                AppBar.Action(
                                    stringResource(MR.strings.action_search),
                                    Icons.Outlined.Search,
                                    onClick = { open(SettingsSearchScreen()) },
                                ),
                            ),
                        )
                    },
                )
            },
        ) { padding ->
            SettingsMenu(
                profileName = profileName,
                account = { open(ProfileTransferScreen()) },
                tracking = { open(SettingsTrackingScreen) },
                appearance = { open(SettingsAppearanceScreen) },
                security = { open(SettingsSecurityScreen) },
                about = { open(AboutScreen) },
                extensions = { open(ExtensionHubScreen()) },
                padding = padding,
                data = { open(SettingsDataScreen) },
                statistics = { open(eu.kanade.tachiyomi.ui.stats.StatsTab) },
                library = { open(SettingsLibraryScreen) },
                browse = { open(SettingsBrowseScreen) },
                reader = { open(SettingsReaderScreen) },
            )
        }
    }
}

/** One local profile entry and a single cohesive group of purposeful settings. */
@Composable
internal fun SettingsMenu(
    profileName: String,
    account: () -> Unit,
    appearance: () -> Unit,
    security: () -> Unit,
    about: () -> Unit,
    tracking: () -> Unit = {},
    extensions: () -> Unit = {},
    padding: PaddingValues = PaddingValues(),
    data: () -> Unit = {},
    statistics: () -> Unit = {},
    library: (() -> Unit)? = null,
    browse: (() -> Unit)? = null,
    reader: (() -> Unit)? = null,
) {
    val maxWidth = recommendedContentMaxWidth()
    Box(
        Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CinematicTokens.ShapeGroupedSurface,
                color = CinematicTokens.Surface,
                border = BorderStroke(1.dp, CinematicTokens.Divider),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp)
                    .cinematicCardAction("Local profile, export or import", account),
            ) {
                Row(
                    Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    LocalProfileAvatar(56.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            profileName.ifBlank { LocalProfilePreferences.DEFAULT_PROFILE_NAME },
                            style = CinematicTokens.AnimeTitleMediumStyle,
                            color = CinematicTokens.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Local profile · Tap to export or import",
                            style = CinematicTokens.BodySmallStyle,
                            color = CinematicTokens.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = CinematicTokens.AccentGold)
                }
            }
            eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader("Viewing")
            SettingsGroup(Modifier.padding(horizontal = 16.dp)) {
                SettingsActionRow(
                    "Anime tracking",
                    "Connect accounts and choose your active tracker",
                    Icons.Outlined.TrackChanges,
                    tracking,
                )
                SettingsRowDivider()
                SettingsActionRow(
                    "Extensions",
                    "Installed providers, repositories and sources",
                    Icons.Outlined.Extension,
                    extensions,
                )
                SettingsRowDivider()
                SettingsActionRow(
                    "Statistics",
                    "Anime viewing patterns and playback activity",
                    Icons.Outlined.BarChart,
                    statistics,
                )
                library?.let {
                    SettingsRowDivider()
                    SettingsActionRow("Library", "Categories and library updates", Icons.Outlined.VideoLibrary, it)
                }
                browse?.let {
                    SettingsRowDivider()
                    SettingsActionRow("Discovery", "Source and browse preferences", Icons.Outlined.Explore, it)
                }
                reader?.let {
                    SettingsRowDivider()
                    SettingsActionRow("Reading", "Reader layout and navigation", Icons.Outlined.Book, it)
                }
            }
            eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader("App")
            SettingsGroup(Modifier.padding(horizontal = 16.dp)) {
                SettingsActionRow("Backup and restore", "Library backups and storage", Icons.Outlined.Storage, data)
                SettingsRowDivider()
                SettingsActionRow(
                    stringResource(MR.strings.pref_category_appearance),
                    "Theme, colors and display",
                    Icons.Outlined.Palette,
                    appearance,
                )
                SettingsRowDivider()
                SettingsActionRow(
                    stringResource(MR.strings.pref_category_security),
                    "App lock and privacy controls",
                    Icons.Outlined.Shield,
                    security,
                )
                SettingsRowDivider()
                SettingsActionRow(
                    stringResource(MR.strings.pref_category_about),
                    "Version, licenses and project",
                    Icons.Outlined.Info,
                    about,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
