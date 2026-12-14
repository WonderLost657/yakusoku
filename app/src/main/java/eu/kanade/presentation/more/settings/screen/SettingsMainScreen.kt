package eu.kanade.presentation.more.settings.screen

import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.more.settings.screen.account.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.more.settings.screen.account.SettingsAccountScreen
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.LocalBackPress
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Extension
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.presentation.util.Screen
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

import androidx.compose.material.icons.outlined.TrackChanges

object SettingsMainScreen : Screen() {
    @Composable override fun Content() = Content(false)

    @Composable fun Content(twoPane: Boolean) {
        val navigator = LocalNavigator.currentOrThrow
        val back = LocalBackPress.current
        val manager = remember { Injekt.get<AuthManager>() }
        val state by manager.state.collectAsState()
        fun open(screen: cafe.adriel.voyager.core.screen.Screen) {
            if (twoPane) navigator.replaceAll(screen) else navigator.push(screen)
        }
        Scaffold(
            containerColor = CinematicTokens.Canvas,
            topBar = { behavior ->
                AppBar(title = stringResource(MR.strings.label_settings), navigateUp = back,
                    scrollBehavior = behavior, actions = {
                        AppBarActions(persistentListOf(AppBar.Action(stringResource(MR.strings.action_search),
                            Icons.Outlined.Search, onClick = { open(SettingsSearchScreen()) })))
                    })
            },
        ) { padding ->
            SettingsMenu(
                state = state,
                account = { open(SettingsAccountScreen) },
                tracking = { open(SettingsTrackingScreen) },
                appearance = { open(SettingsAppearanceScreen) },
                security = { open(SettingsSecurityScreen) },
                about = { open(AboutScreen) },
                extensions = { open(ExtensionHubScreen()) },
                padding = padding,
                manager = manager,
                data = { open(SettingsDataScreen) },
                statistics = { open(eu.kanade.tachiyomi.ui.stats.StatsTab) },
                library = { open(SettingsLibraryScreen) },
                browse = { open(SettingsBrowseScreen) },
                reader = { open(SettingsReaderScreen) },
            )
        }
    }
}

/** One account entry and a single cohesive group of purposeful settings. */
@Composable
internal fun SettingsMenu(
    state: AuthState,
    account: () -> Unit,
    appearance: () -> Unit,
    security: () -> Unit,
    about: () -> Unit,
    tracking: () -> Unit = {},
    extensions: () -> Unit = {},
    padding: PaddingValues = PaddingValues(),
    manager: AuthManager? = null,
    data: () -> Unit = {},
    statistics: () -> Unit = {},
    library: (() -> Unit)? = null,
    browse: (() -> Unit)? = null,
    reader: (() -> Unit)? = null,
) {
    val user = (state as? AuthState.Authenticated)?.user ?: (state as? AuthState.FirebaseAuthenticated)?.user ?: (state as? AuthState.BackendUnavailable)?.user
    val avatar = rememberAccountAvatar(user, manager)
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
                .cinematicCardAction(if (user == null) "Sign in or create an account" else "Edit profile", account),
        ) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AccountAvatar(user, avatar, 56.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(user?.displayName?.takeIf { it.isNotBlank() } ?: user?.username ?: "Guest",
                        style = CinematicTokens.AnimeTitleMediumStyle,
                        color = CinematicTokens.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(user?.email ?: "Sign in or create an account", style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (user != null) Text("Manage profile", style = CinematicTokens.LabelMediumStyle, color = CinematicTokens.AccentGold)
                }
                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = CinematicTokens.AccentGold)
            }
        }
        eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader("Viewing")
        SettingsGroup(Modifier.padding(horizontal = 16.dp)) {
            SettingsActionRow("Anime tracking", "Connect accounts and choose your active tracker", Icons.Outlined.TrackChanges, tracking)
            SettingsRowDivider()
            SettingsActionRow("Extensions", "Installed providers, repositories and sources", Icons.Outlined.Extension, extensions)
            SettingsRowDivider()
            SettingsActionRow("Statistics", "Anime viewing patterns and playback activity", Icons.Outlined.BarChart, statistics)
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
            SettingsActionRow(stringResource(MR.strings.pref_category_appearance), "Theme, colors and display", Icons.Outlined.Palette, appearance)
            SettingsRowDivider()
            SettingsActionRow(stringResource(MR.strings.pref_category_security), "App lock and privacy controls", Icons.Outlined.Shield, security)
            SettingsRowDivider()
            SettingsActionRow(stringResource(MR.strings.pref_category_about), "Version, licenses and project", Icons.Outlined.Info, about)
        }
        Spacer(Modifier.height(8.dp))
    }
    }
}
