package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.more.settings.screen.account.SettingsAccountScreen
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import kotlinx.collections.immutable.persistentListOf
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
        val manager = remember { Injekt.get<AuthManager>() }
        val state by manager.state.collectAsState()
        fun open(screen: cafe.adriel.voyager.core.screen.Screen) {
            if (twoPane) navigator.replaceAll(screen) else navigator.push(screen)
        }
        Scaffold(topBar = { behavior ->
            AppBar(title = stringResource(MR.strings.label_settings), navigateUp = back,
                scrollBehavior = behavior, actions = {
                    AppBarActions(persistentListOf(AppBar.Action(stringResource(MR.strings.action_search),
                        Icons.Outlined.Search, onClick = { open(SettingsSearchScreen()) })))
                })
        }) { padding ->
            SettingsMenu(state, { open(SettingsAccountScreen) }, { open(SettingsAppearanceScreen) },
                { open(SettingsSecurityScreen) }, { open(AboutScreen) }, padding)
        }
    }
}

/** One account entry, with only purposeful settings remaining in the root menu. */
@Composable
internal fun SettingsMenu(state: AuthState, account: () -> Unit, appearance: () -> Unit,
    security: () -> Unit, about: () -> Unit, padding: PaddingValues = PaddingValues(),
) {
    val user = (state as? AuthState.Authenticated)?.user ?: (state as? AuthState.BackendUnavailable)?.user
    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Surface(shape = CinematicTokens.ShapeCard, color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(onClick = account)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Filled.PersonOutline, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(user?.displayName?.takeIf { it.isNotBlank() } ?: user?.username ?: "Guest", style = MaterialTheme.typography.titleMedium)
                        Text(user?.email ?: "Sign in or create an account", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { TextPreferenceWidget(title = stringResource(MR.strings.pref_category_appearance), onPreferenceClick = appearance) }
        item { TextPreferenceWidget(title = stringResource(MR.strings.pref_category_security), onPreferenceClick = security) }
        item { TextPreferenceWidget(title = stringResource(MR.strings.pref_category_about), onPreferenceClick = about) }
    }
}
