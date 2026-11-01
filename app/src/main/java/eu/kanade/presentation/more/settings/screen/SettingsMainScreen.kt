package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import eu.kanade.presentation.more.settings.screen.account.SettingsAccountScreen
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.setting.PlayerSettingsScreen
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import cafe.adriel.voyager.core.screen.Screen as VoyagerScreen

object SettingsMainScreen : Screen() {
    @Composable
    override fun Content() {
        Content(twoPane = false)
    }

    @Composable
    private fun getPalerSurface(): Color {
        val surface = MaterialTheme.colorScheme.surface
        val dark = isSystemInDarkTheme()
        return remember(surface, dark) {
            val arr = FloatArray(3)
            ColorUtils.colorToHSL(surface.toArgb(), arr)
            arr[2] = if (dark) {
                arr[2] - 0.05f
            } else {
                arr[2] + 0.02f
            }.coerceIn(0f, 1f)
            Color.hsl(arr[0], arr[1], arr[2])
        }
    }

    @Composable
    fun Content(twoPane: Boolean) {
        val navigator = LocalNavigator.currentOrThrow
        val backPress = LocalBackPress.currentOrThrow
        val containerColor = if (twoPane) getPalerSurface() else MaterialTheme.colorScheme.surface
        val topBarState = rememberTopAppBarState()

        val authManager = remember { Injekt.get<AuthManager>() }
        val authState by authManager.state.collectAsState()

        Scaffold(
            topBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(topBarState),
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.label_settings),
                    navigateUp = backPress::invoke,
                    actions = {
                        AppBarActions(
                            persistentListOf(
                                AppBar.Action(
                                    title = stringResource(MR.strings.action_search),
                                    icon = Icons.Outlined.Search,
                                    onClick = { navigator.navigate(SettingsSearchScreen(), twoPane) },
                                ),
                            ),
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
            containerColor = containerColor,
            content = { contentPadding ->
                val state = rememberLazyListState()
                val indexSelected = if (twoPane) {
                    items.indexOfFirst { it.screen::class == navigator.items.first()::class }
                        .also {
                            LaunchedEffect(Unit) {
                                state.animateScrollToItem(it)
                                if (it > 0) {
                                    topBarState.contentOffset = topBarState.heightOffsetLimit
                                }
                            }
                        }
                } else {
                    null
                }

                LazyColumn(
                    state = state,
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 1. Authoritative Stitch Header Context
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Settings & Preferences",
                                    style = CinematicTokens.ScreenHeadingStyle.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = CinematicTokens.TextPrimary,
                                    ),
                                )
                                Text(
                                    text = "設定",
                                    style = CinematicTokens.JapaneseSubtitleStyle.copy(
                                        color = CinematicTokens.PrimaryCoral,
                                        fontSize = 14.sp,
                                    ),
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Fine-tune streaming engines, sync, and display",
                                style = CinematicTokens.BodySmallStyle.copy(
                                    color = CinematicTokens.TextSecondary,
                                ),
                            )
                        }
                    }

                    // 2. Authoritative Stitch User Profile Card
                    item {
                        val currentUsername = when (val s = authState) {
                            is AuthState.Authenticated -> s.user.username
                            is AuthState.BackendUnavailable -> s.user?.username ?: "AnimeVoyager"
                            else -> "AnimeVoyager"
                        }
                        val userHandle = when (val s = authState) {
                            is AuthState.Authenticated -> "@${s.user.username.lowercase()}"
                            is AuthState.BackendUnavailable -> "@${s.user?.username?.lowercase() ?: "voyager_san"}"
                            else -> "@voyager_san"
                        }

                        Surface(
                            shape = CinematicTokens.ShapeLarge,
                            color = CinematicTokens.ElevatedSurface,
                            border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clickable { navigator.navigate(SettingsAccountScreen, twoPane) },
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.sweepGradient(
                                                    listOf(
                                                        CinematicTokens.PrimaryCoral,
                                                        CinematicTokens.AccentGold,
                                                        CinematicTokens.PrimaryCoral,
                                                    ),
                                                ),
                                            )
                                            .padding(2.5.dp),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = CinematicTokens.SurfaceContainerHighest,
                                            modifier = Modifier.fillMaxSize(),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.PersonOutline,
                                                    contentDescription = null,
                                                    tint = CinematicTokens.PrimaryCoral,
                                                    modifier = Modifier.size(28.dp),
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = currentUsername,
                                            style = CinematicTokens.SectionHeadingStyle.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = CinematicTokens.TextPrimary,
                                            ),
                                        )
                                        Text(
                                            text = userHandle,
                                            style = CinematicTokens.BodySmallStyle.copy(
                                                color = CinematicTokens.TextSecondary,
                                            ),
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        CinematicTag(
                                            text = "Yakusoku Member • Torii Supporter",
                                            backgroundColor = CinematicTokens.SecondaryContainer,
                                            textColor = CinematicTokens.PrimaryCoral,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Surface(
                                    shape = CinematicTokens.ShapeMedium,
                                    color = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.70f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Surface(
                                                shape = CinematicTokens.ShapeSmall,
                                                color = Color(0xFF02A9FF).copy(alpha = 0.20f),
                                            ) {
                                                Text(
                                                    text = "AL",
                                                    color = Color(0xFF02A9FF),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                            Text(
                                                text = "AniList Synced",
                                                style = CinematicTokens.LabelMediumStyle.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = CinematicTokens.TextPrimary,
                                                ),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF10B981)),
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Sync,
                                                contentDescription = null,
                                                tint = CinematicTokens.TextSecondary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = "Active",
                                                style = CinematicTokens.BodySmallStyle.copy(
                                                    color = CinematicTokens.TextSecondary,
                                                    fontSize = 11.sp,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Authoritative Stitch Grouped Settings Sections
                    sections.forEach { section ->
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(bottom = 6.dp, start = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = section.icon,
                                        contentDescription = null,
                                        tint = CinematicTokens.PrimaryCoral,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = section.title,
                                        style = CinematicTokens.LabelMediumStyle.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = CinematicTokens.TextPrimary,
                                        ),
                                    )
                                }

                                Surface(
                                    shape = CinematicTokens.ShapeLarge,
                                    color = CinematicTokens.ElevatedSurface,
                                    border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column {
                                        section.items.forEachIndexed { itemIndex, item ->
                                            if (itemIndex > 0) {
                                                HorizontalDivider(
                                                    color = CinematicTokens.SubtleBorder.copy(alpha = 0.40f),
                                                    modifier = Modifier.padding(horizontal = 16.dp),
                                                )
                                            }
                                            val globalIndex = items.indexOf(item)
                                            val selected = indexSelected == globalIndex
                                            var modifier: Modifier = Modifier
                                            var contentColor = LocalContentColor.current
                                            if (twoPane) {
                                                modifier = Modifier
                                                    .padding(horizontal = 8.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .then(
                                                        if (selected) {
                                                            Modifier.background(
                                                                CinematicTokens.SurfaceContainerHighest,
                                                            )
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                if (selected) {
                                                    contentColor = CinematicTokens.PrimaryCoral
                                                }
                                            }
                                            CompositionLocalProvider(LocalContentColor provides contentColor) {
                                                TextPreferenceWidget(
                                                    modifier = modifier,
                                                    title = item.title ?: item.titleRes?.let { stringResource(it) }.orEmpty(),
                                                    subtitle = item.formatSubtitle(),
                                                    icon = item.icon,
                                                    iconTint = CinematicTokens.PrimaryCoral,
                                                    onPreferenceClick = { navigator.navigate(item.screen, twoPane) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            },
        )
    }

    private fun Navigator.navigate(screen: VoyagerScreen, twoPane: Boolean) {
        if (twoPane) replaceAll(screen) else push(screen)
    }

    private data class Item(
        val titleRes: StringResource? = null,
        val title: String? = null,
        val subtitleRes: StringResource? = null,
        val formatSubtitle: @Composable () -> String? = { subtitleRes?.let { stringResource(it) } },
        val icon: ImageVector,
        val screen: VoyagerScreen,
    )

    private data class Section(
        val title: String,
        val icon: ImageVector,
        val items: List<Item>,
    )

    private val accountItem = Item(
        title = "Account",
        formatSubtitle = {
            val authManager = remember { Injekt.get<AuthManager>() }
            val authState by authManager.state.collectAsState()
            when (val state = authState) {
                is AuthState.Authenticated -> state.user.username
                is AuthState.BackendUnavailable -> state.user?.username ?: "Offline"
                else -> "Guest"
            }
        },
        icon = Icons.Filled.PersonOutline,
        screen = SettingsAccountScreen,
    )

    private val appearanceItem = Item(
        titleRes = MR.strings.pref_category_appearance,
        subtitleRes = MR.strings.pref_appearance_summary,
        icon = Icons.Outlined.Palette,
        screen = SettingsAppearanceScreen,
    )

    private val libraryItem = Item(
        titleRes = MR.strings.pref_category_library,
        subtitleRes = AYMR.strings.pref_library_summary,
        icon = Icons.Outlined.CollectionsBookmark,
        screen = SettingsLibraryScreen,
    )

    private val playerItem = Item(
        titleRes = AYMR.strings.label_player,
        subtitleRes = AYMR.strings.pref_player_settings_summary,
        icon = Icons.Outlined.VideoSettings,
        screen = PlayerSettingsScreen(mainSettings = true),
    )

    private val downloadsItem = Item(
        titleRes = MR.strings.pref_category_downloads,
        subtitleRes = MR.strings.pref_downloads_summary,
        icon = Icons.Outlined.GetApp,
        screen = SettingsDownloadScreen,
    )

    private val trackingItem = Item(
        titleRes = MR.strings.pref_category_tracking,
        subtitleRes = MR.strings.pref_tracking_summary,
        icon = Icons.Outlined.Sync,
        screen = SettingsTrackingScreen,
    )

    private val dataItem = Item(
        titleRes = MR.strings.label_data_storage,
        subtitleRes = MR.strings.pref_backup_summary,
        icon = Icons.Outlined.Storage,
        screen = SettingsDataScreen,
    )

    private val securityItem = Item(
        titleRes = MR.strings.pref_category_security,
        subtitleRes = MR.strings.pref_security_summary,
        icon = Icons.Outlined.Security,
        screen = SettingsSecurityScreen,
    )

    private val advancedItem = Item(
        titleRes = MR.strings.pref_category_advanced,
        subtitleRes = MR.strings.pref_advanced_summary,
        icon = Icons.Outlined.Code,
        screen = SettingsAdvancedScreen,
    )

    private val aboutItem = Item(
        titleRes = MR.strings.pref_category_about,
        formatSubtitle = {
            "${stringResource(MR.strings.app_name)} ${AboutScreen.getVersionName(
                withBuildDate = false,
            )}"
        },
        icon = Icons.Outlined.Info,
        screen = AboutScreen,
    )

    private val sections = listOf(
        Section(
            title = "Account & Profile",
            icon = Icons.Filled.PersonOutline,
            items = listOf(accountItem),
        ),
        Section(
            title = "Library & Sync",
            icon = Icons.Outlined.CollectionsBookmark,
            items = listOf(libraryItem, trackingItem),
        ),
        Section(
            title = "Interface & Security",
            icon = Icons.Outlined.Palette,
            items = listOf(appearanceItem, securityItem),
        ),
        Section(
            title = "About & Information",
            icon = Icons.Outlined.Info,
            items = listOf(aboutItem),
        ),
    )

    private val items = sections.flatMap { it.items }
}
