package eu.kanade.tachiyomi.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import eu.kanade.presentation.theme.cinematicPressFeedback
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabNavigator
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import eu.kanade.tachiyomi.ui.download.DownloadsTab
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.schedule.ScheduleTab
import eu.kanade.tachiyomi.ui.search.SearchTab
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import soup.compose.material.motion.animation.materialFadeThroughIn
import soup.compose.material.motion.animation.materialFadeThroughOut
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.NavigationRail
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy

object HomeScreen : Screen() {

    private val librarySearchEvent = Channel<String>()
    private val openTabEvent = Channel<Tab>()
    internal val bottomNavVisible = MutableStateFlow(true)

    private const val TAB_FADE_DURATION = CinematicTokens.DurationFastMs
    private const val TAB_NAVIGATOR_KEY = "HomeTabs"

    private val uiPreferences: UiPreferences by injectLazy()
    private val defaultTab get() = uiPreferences.startScreen().get().tab
    private val moreTab get() = uiPreferences.navStyle().get().moreTab

    @Composable
    override fun Content() {
        val navStyle by uiPreferences.navStyle().collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()

        val basePreferences = remember { Injekt.get<eu.kanade.domain.base.BasePreferences>() }
        val authPreferences = remember { Injekt.get<eu.kanade.domain.auth.service.AuthPreferences>() }
        val shownOnboarding by basePreferences.shownOnboardingFlow().collectAsState()
        val accountInvitationSeen by basePreferences.accountInvitationSeen().collectAsState()
        val isLoggedIn by authPreferences.isLoggedIn().collectAsState()

        var showAccountInvitationDialog by remember { androidx.compose.runtime.mutableStateOf(false) }

        LaunchedEffect(shownOnboarding, accountInvitationSeen, isLoggedIn) {
            if (shownOnboarding && !accountInvitationSeen && !isLoggedIn) {
                showAccountInvitationDialog = true
            }
        }

        if (showAccountInvitationDialog) {
            eu.kanade.presentation.components.YakusokuAccountInvitationDialog(
                onSignIn = {
                    basePreferences.accountInvitationSeen().set(true)
                    showAccountInvitationDialog = false
                    navigator.push(eu.kanade.presentation.more.settings.screen.account.SettingsAccountScreen)
                },
                onDismiss = {
                    basePreferences.accountInvitationSeen().set(true)
                    showAccountInvitationDialog = false
                },
            )
        }
        TabNavigator(
            tab = defaultTab,
            key = TAB_NAVIGATOR_KEY,
        ) { tabNavigator ->
            CompositionLocalProvider(LocalNavigator provides navigator) {
                Scaffold(
                    startBar = {
                        if (isTabletUi()) {
                            NavigationRail(
                                containerColor = CinematicTokens.Surface,
                                contentColor = CinematicTokens.TextPrimary,
                            ) {
                                navStyle.tabs.fastForEach {
                                    NavigationRailItem(it)
                                }
                            }
                        }
                    },
                    contentWindowInsets = WindowInsets(0),
                ) { contentPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding)
                            .consumeWindowInsets(contentPadding),
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f)) {
                                eu.kanade.presentation.theme.CinematicTabContent(tabNavigator)
                            }

                            if (!isTabletUi()) {
                                val bottomNavVisible by HomeScreen.bottomNavVisible.collectAsState()
                                AnimatedVisibility(
                                    visible = bottomNavVisible,
                                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    StitchNavigationBar(
                                        tabs = navStyle.tabs,
                                        currentTab = tabNavigator.current,
                                        onSelectTab = { tab ->
                                            if (tabNavigator.current::class != tab::class) {
                                                tabNavigator.current = tab
                                            } else {
                                                scope.launch { tab.onReselect(navigator) }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val goToStartScreen = {
                tabNavigator.current = defaultTab
            }
            BackHandler(
                enabled = tabNavigator.current is SearchTab || (tabNavigator.current != defaultTab && tabNavigator.current != HomeTab),
                onBack = { if (tabNavigator.current is SearchTab) tabNavigator.current = DiscoveryTab else goToStartScreen() },
            )

            LaunchedEffect(Unit) {
                launch {
                    librarySearchEvent.receiveAsFlow().collectLatest {
                        tabNavigator.current = SearchTab(initialQuery = it)
                    }
                }
                launch {
                    openTabEvent.receiveAsFlow().collectLatest { requestedTab ->
                        val it = requestedTab.withoutLegacyHistory()
                        tabNavigator.current = when (it) {
                            is Tab.Home -> HomeTab
                            is Tab.Schedule -> ScheduleTab
                            is Tab.Search -> SearchTab(it.query.orEmpty())
                            is Tab.AnimeLib -> AnimeLibraryTab
                            is Tab.Library -> AnimeLibraryTab
                            is Tab.Updates -> ScheduleTab
                            is Tab.History -> AnimeLibraryTab
                            is Tab.Browse -> DiscoveryTab
                            is Tab.Discovery -> DiscoveryTab
                            is Tab.More -> MoreTab
                        }

                        if (it is Tab.AnimeLib && it.animeIdToOpen != null) {
                            navigator.push(AnimeScreen(it.animeIdToOpen))
                        }
                        if (it is Tab.More && it.toDownloads) {
                            navigator.push(DownloadsTab)
                        }
                    }
                }
            }
        }
    }

    private fun isSelectedTab(tab: eu.kanade.presentation.util.Tab, current: cafe.adriel.voyager.navigator.tab.Tab): Boolean =
        tab::class == current::class || (tab == DiscoveryTab && current is SearchTab)

    @Composable
    private fun StitchNavigationBar(
        tabs: List<eu.kanade.presentation.util.Tab>,
        currentTab: cafe.adriel.voyager.navigator.tab.Tab,
        onSelectTab: (eu.kanade.presentation.util.Tab) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        val dockShape = RoundedCornerShape(32.dp)
        val selectedIndex = tabs.indexOfFirst { isSelectedTab(it, currentTab) }.coerceAtLeast(0)

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = dockShape,
                        ambientColor = Color.Black,
                        spotColor = CinematicTokens.ElectricViolet.copy(alpha = 0.25f),
                    ),
                shape = dockShape,
                color = CinematicTokens.GlassDockSurface,
                border = BorderStroke(
                    1.dp,
                    CinematicTokens.specularBorderBrush(
                        highlightAlpha = 0.35f,
                        baseAlpha = 0.08f,
                        accentAlpha = 0.30f,
                    ),
                ),
            ) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                ) {
                    val tabCount = tabs.size.coerceAtLeast(1)
                    val tabWidth = maxWidth / tabCount
                    val animatedOffset by animateDpAsState(
                        targetValue = tabWidth * selectedIndex,
                        animationSpec = CinematicTokens.springPlayful(),
                        label = "dockGliderOffset",
                    )

                    // Kinetic morphing/gliding selection capsule
                    Box(
                        modifier = Modifier
                            .offset(x = animatedOffset)
                            .width(tabWidth)
                            .fillMaxHeight()
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(CinematicTokens.ElectricViolet.copy(alpha = 0.18f))
                            .border(
                                BorderStroke(1.dp, CinematicTokens.ElectricViolet.copy(alpha = 0.32f)),
                                RoundedCornerShape(24.dp),
                            ),
                    )

                    Row(
                        modifier = Modifier.fillMaxSize().selectableGroup(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        tabs.forEach { tab ->
                            FloatingDockItem(
                                tab = tab,
                                selected = isSelectedTab(tab, currentTab),
                                onClick = { onSelectTab(tab) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun FloatingDockItem(
        tab: eu.kanade.presentation.util.Tab,
        selected: Boolean,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        val pressSource = remember { MutableInteractionSource() }
        val tabTitle = tab.options.title
        val activeColor = CinematicTokens.ElectricViolet
        val inactiveColor = CinematicTokens.TextSecondary.copy(alpha = 0.70f)
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

        val contentColor by animateColorAsState(
            targetValue = if (selected) activeColor else inactiveColor,
            animationSpec = CinematicTokens.fastTween(),
            label = "navigationItemColor",
        )

        val iconScale by animateFloatAsState(
            targetValue = if (selected) 1.08f else 1.0f,
            animationSpec = CinematicTokens.springPlayful(),
            label = "dockIconScale",
        )

        val itemPillShape = RoundedCornerShape(24.dp)

        Box(
            modifier = modifier
                .fillMaxHeight()
                .padding(vertical = 4.dp, horizontal = 2.dp)
                .cinematicPressFeedback(pressSource, pressScale = 0.95f)
                .clip(itemPillShape)
                .clickable(
                    interactionSource = pressSource,
                    indication = androidx.compose.material3.ripple(bounded = true, color = activeColor),
                    role = Role.Tab,
                    onClick = {
                        runCatching {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        }
                        onClick()
                    },
                )
                .semantics {
                    this.selected = selected
                    this.contentDescription = tabTitle
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalContentColor provides contentColor) {
                        NavigationIconItem(tab)
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tabTitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    @Composable
    fun NavigationRailItem(tab: eu.kanade.presentation.util.Tab) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = isSelectedTab(tab, tabNavigator.current)
        NavigationRailItem(
            selected = selected,
            onClick = {
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = {
                Text(
                    text = tab.options.title,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            alwaysShowLabel = true,
            modifier = Modifier.semantics {
                this.role = Role.Tab
            },
            colors = NavigationRailItemDefaults.colors(
                indicatorColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.16f),
                selectedIconColor = CinematicTokens.PrimaryCoral,
                selectedTextColor = CinematicTokens.PrimaryCoral,
                unselectedIconColor = CinematicTokens.TextSecondary,
                unselectedTextColor = CinematicTokens.TextSecondary,
            ),
        )
    }

    @Composable
    private fun NavigationIconItem(tab: eu.kanade.presentation.util.Tab) {
        BadgedBox(
            badge = {
                if (AnimeLibraryTab::class.isInstance(tab)) {
                    val count by produceState(initialValue = 0) {
                        val pref = Injekt.get<LibraryPreferences>()
                        pref.newAnimeUpdatesCount().changes().collectLatest {
                            value = if (pref.newShowUpdatesCount().get()) it else 0
                        }
                    }
                    if (count > 0) {
                        Badge {
                            val desc = pluralStringResource(
                                MR.plurals.notification_chapters_generic,
                                count = count,
                                count,
                            )
                            Text(
                                text = count.toString(),
                                modifier = Modifier.semantics { contentDescription = desc },
                            )
                        }
                    }
                }
            },
        ) {
            Icon(
                painter = tab.options.icon!!,
                contentDescription = null,
                tint = LocalContentColor.current,
            )
        }
    }

    suspend fun search(query: String) {
        librarySearchEvent.send(query)
    }

    suspend fun openTab(tab: Tab) {
        openTabEvent.send(tab)
    }

    suspend fun showBottomNav(show: Boolean) {
        bottomNavVisible.value = show
    }

    sealed interface Tab {
        data object Home : Tab
        data object Schedule : Tab
        data class Search(val query: String? = null) : Tab
        data class AnimeLib(val animeIdToOpen: Long? = null) : Tab
        data class Library(val mangaIdToOpen: Long? = null) : Tab
        data object Updates : Tab
        // Keep the serialized legacy token; normalization redirects it to saved Library.
        data object History : Tab
        data object Discovery : Tab
        data class Browse(val toExtensions: Boolean = false, val anime: Boolean = false) : Tab
        data class More(val toDownloads: Boolean) : Tab
    }
}
