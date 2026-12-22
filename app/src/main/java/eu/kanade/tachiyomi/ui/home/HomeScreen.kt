package eu.kanade.tachiyomi.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.createChildTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.clearAndSetSemantics
import eu.kanade.presentation.theme.MediaDestination
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import cafe.adriel.voyager.navigator.tab.Tab as VoyagerTab
import eu.kanade.domain.ui.MediaMode
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryTab
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.runtime.collectAsState
import eu.kanade.presentation.theme.cinematicPressFeedback
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.isTabletUi
import mihon.core.designsystem.utils.isExpandedWidthWindow
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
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

    internal val FloatingNavPillHeight = 64.dp
    internal val FloatingNavPillVerticalPadding = 4.dp
    internal val FloatingNavPillBottomMargin = 12.dp
    internal val FloatingMediaPillGap = 10.dp
    internal val FloatingMediaPillHeight = 48.dp
    internal val FloatingNavOnlyBottomChromePadding =
        FloatingNavPillBottomMargin +
            FloatingNavPillHeight +
            (FloatingNavPillVerticalPadding * 2)
    internal val FloatingBottomChromePadding =
        FloatingNavOnlyBottomChromePadding +
            FloatingMediaPillGap +
            FloatingMediaPillHeight

    internal fun showMediaSelectorFor(tab: VoyagerTab): Boolean = tab !is MoreTab

    internal fun floatingPillPaddingFor(
        useNavigationRail: Boolean,
        bottomNavVisible: Boolean,
        showMediaSelector: Boolean,
        navBarBottom: androidx.compose.ui.unit.Dp,
    ): androidx.compose.ui.unit.Dp = if (!useNavigationRail && bottomNavVisible) {
        (if (showMediaSelector) FloatingBottomChromePadding else FloatingNavOnlyBottomChromePadding) + navBarBottom
    } else {
        0.dp
    }

    private val uiPreferences: UiPreferences by injectLazy()

    @Composable
    @OptIn(androidx.compose.animation.core.ExperimentalTransitionApi::class)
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
        MediaNavigator(uiPreferences) { tabNavigator, mode, defaultTab, switchTo ->
            val destination = updateTransition(MediaDestination(mode, tabNavigator.current), label = "destination")
            val media = destination.createChildTransition { it.mode }
            val tabs = if (mode == MediaMode.MANGA) mangaTabs else navStyle.tabs
            val useNavigationRail = isTabletUi() || isExpandedWidthWindow()
            val motionEnabled = cinematicMotionEnabled()
            val bottomNavVisible by HomeScreen.bottomNavVisible.collectAsState()
            val showMediaSelector = showMediaSelectorFor(tabNavigator.current)
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val floatingPillPadding = floatingPillPaddingFor(
                useNavigationRail = useNavigationRail,
                bottomNavVisible = bottomNavVisible,
                showMediaSelector = showMediaSelector,
                navBarBottom = navBarBottom,
            )
            val mediaPillEnter = if (motionEnabled) {
                androidx.compose.animation.expandVertically(CinematicTokens.tabEnterTween()) +
                    fadeIn(CinematicTokens.tabEnterTween())
            } else {
                EnterTransition.None
            }
            val mediaPillExit = if (motionEnabled) {
                androidx.compose.animation.shrinkVertically(CinematicTokens.tabExitTween()) +
                    fadeOut(CinematicTokens.tabExitTween())
            } else {
                ExitTransition.None
            }
            val bottomChromeEnter = if (motionEnabled) {
                slideInVertically(CinematicTokens.tabEnterTween()) { it } +
                    fadeIn(CinematicTokens.tabEnterTween())
            } else {
                EnterTransition.None
            }
            val bottomChromeExit = if (motionEnabled) {
                slideOutVertically(CinematicTokens.tabExitTween()) { it } +
                    fadeOut(CinematicTokens.tabExitTween())
            } else {
                ExitTransition.None
            }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                Scaffold(
                    startBar = {
                        if (useNavigationRail) {
                            Row(Modifier.fillMaxHeight()) {
                                NavigationRail(
                                    containerColor = eu.kanade.presentation.theme.CinematicTheme.colors.canvas,
                                    contentColor = CinematicTokens.TextPrimary,
                                    tonalElevation = 0.dp,
                                ) {
                                    if (showMediaSelector) {
                                        MediaSelector(mode, switchTo, vertical = true, transition = media)
                                    }
                                    tabs.fastForEach {
                                        NavigationRailItem(it, media)
                                    }
                                }
                                androidx.compose.material3.VerticalDivider(
                                    color = eu.kanade.presentation.theme.CinematicTheme.colors.divider,
                                    thickness = 1.dp,
                                )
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
                        CompositionLocalProvider(
                            eu.kanade.presentation.theme.LocalFloatingPillPadding provides floatingPillPadding,
                        ) {
                            eu.kanade.presentation.theme.CinematicTabContent(tabNavigator, transition = destination)
                        }

                        if (!useNavigationRail) {
                            AnimatedVisibility(
                                visible = bottomNavVisible,
                                enter = bottomChromeEnter,
                                exit = bottomChromeExit,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(bottom = FloatingNavPillBottomMargin),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(FloatingMediaPillGap),
                                ) {
                                    AnimatedVisibility(
                                        visible = showMediaSelector,
                                        enter = mediaPillEnter,
                                        exit = mediaPillExit,
                                    ) {
                                        MediaSelector(mode, switchTo, transition = media)
                                    }
                                    YakusokuNavigationBar(
                                        tabs = tabs,
                                        media = media,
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
            LaunchedEffect(mode, tabNavigator.current::class) {
                if (mode == MediaMode.MANGA) return@LaunchedEffect
                val context = when (tabNavigator.current) {
                    is HomeTab -> tachiyomi.domain.ytie.model.YtieScreenContext.HOME
                    is SearchTab -> tachiyomi.domain.ytie.model.YtieScreenContext.SEARCH
                    is DiscoveryTab -> tachiyomi.domain.ytie.model.YtieScreenContext.DISCOVERY
                    is AnimeLibraryTab -> tachiyomi.domain.ytie.model.YtieScreenContext.LIBRARY
                    is ScheduleTab -> tachiyomi.domain.ytie.model.YtieScreenContext.SCHEDULE
                    is MoreTab -> tachiyomi.domain.ytie.model.YtieScreenContext.MORE
                    else -> return@LaunchedEffect
                }
                runCatching {
                    Injekt.get<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>()
                        .onScreenTransition(context, trigger = "tab_navigation")
                }
            }
            BackHandler(
                enabled = tabNavigator.current is SearchTab || (tabNavigator.current != defaultTab && tabNavigator.current != HomeTab),
                onBack = { if (tabNavigator.current is SearchTab) tabNavigator.current = DiscoveryTab else goToStartScreen() },
            )

            LaunchedEffect(Unit) {
                launch {
                    librarySearchEvent.receiveAsFlow().collectLatest {
                        switchTo(MediaMode.ANIME)
                        tabNavigator.current = SearchTab(initialQuery = it)
                    }
                }
                launch {
                    openTabEvent.receiveAsFlow().collectLatest { requestedTab ->
                        val it = requestedTab.withoutLegacyHistory()
                        when (it) {
                            is Tab.Library, Tab.Updates -> switchTo(MediaMode.MANGA)
                            is Tab.Browse -> switchTo(if (it.anime) MediaMode.ANIME else MediaMode.MANGA)
                            Tab.More -> Unit
                            else -> switchTo(MediaMode.ANIME)
                        }
                        tabNavigator.current = when (it) {
                            is Tab.Home -> HomeTab
                            is Tab.Schedule -> ScheduleTab
                            is Tab.Search -> SearchTab(it.query.orEmpty())
                            is Tab.AnimeLib -> AnimeLibraryTab
                            is Tab.Library -> MangaLibraryTab
                            is Tab.Updates -> MangaUpdatesTab
                            is Tab.History -> AnimeLibraryTab
                            is Tab.Browse -> if (it.anime) DiscoveryTab else MangaExploreTab
                            is Tab.Discovery -> DiscoveryTab
                            is Tab.More -> MoreTab
                        }

                        if (it is Tab.Library && it.mangaIdToOpen != null) {
                            navigator.push(MangaScreen(it.mangaIdToOpen))
                        }
                        if (it is Tab.AnimeLib && it.animeIdToOpen != null) {
                            navigator.push(AnimeScreen(it.animeIdToOpen))
                        }
                    }
                }
            }
        }
    }

    @Composable
    internal fun MediaNavigator(
        preferences: UiPreferences,
        content: @Composable (TabNavigator, MediaMode, VoyagerTab, (MediaMode) -> Unit) -> Unit,
    ) {
        val preference = remember { preferences.mediaMode() }
        var mode by remember { mutableStateOf(preference.get()) }
        val animeStart = remember { preferences.startScreen().get().tab }
        val defaultTab = if (mode == MediaMode.MANGA) MangaHomeTab else animeStart
        TabNavigator(
            tab = defaultTab,
            key = TAB_NAVIGATOR_KEY,
        ) { tabNavigator ->
            var anime by rememberSaveable { mutableStateOf<VoyagerTab>(animeStart) }
            var manga by rememberSaveable { mutableStateOf<VoyagerTab>(MangaHomeTab) }
            fun switchTo(next: MediaMode) {
                if (mode == next) return
                if (mode == MediaMode.ANIME) anime = tabNavigator.current else manga = tabNavigator.current
                mode = next
                preference.set(next)
                val saved = if (next == MediaMode.MANGA) manga else anime
                val current = tabNavigator.current
                tabNavigator.current = when {
                    current == MoreTab -> MoreTab
                    current is SearchTab || saved is SearchTab -> saved
                    current == HomeTab -> MangaHomeTab
                    current == MangaHomeTab -> HomeTab
                    current == DiscoveryTab -> MangaExploreTab
                    current == MangaExploreTab -> DiscoveryTab
                    current == ScheduleTab -> MangaUpdatesTab
                    current == MangaUpdatesTab -> ScheduleTab
                    current == AnimeLibraryTab -> MangaLibraryTab
                    current == MangaLibraryTab -> AnimeLibraryTab
                    else -> saved
                }
            }
            content(tabNavigator, mode, defaultTab, ::switchTo)
        }
    }

    @Composable
    internal fun MediaSelector(
        mode: MediaMode,
        onSelect: (MediaMode) -> Unit,
        vertical: Boolean = false,
        transition: Transition<MediaMode> = updateTransition(mode, label = "media"),
    ) {
        val motion = cinematicMotionEnabled()
        val position by transition.animateFloat(
            transitionSpec = {
                if (motion) {
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                } else {
                    snap()
                }
            },
            label = "mediaIndicator",
        ) { if (it == MediaMode.ANIME) 0f else 1f }
        val themeColors = eu.kanade.presentation.theme.CinematicTheme.colors
        val elevation = if (vertical) 2.dp else 10.dp
        val floatingPillColor = themeColors.surface.copy(alpha = 0.92f)
        val floatingPillBorder = remember { Color.White.copy(alpha = 0.08f) }
        val surfaceColor = if (vertical) {
            themeColors.elevatedSurface
        } else {
            floatingPillColor
        }
        val borderColor = if (vertical) themeColors.divider else floatingPillBorder
        val track = Modifier
            .shadow(
                elevation = elevation,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.45f),
            )
            .background(surfaceColor, CircleShape)
            .border(1.dp, borderColor, CircleShape)
            .selectableGroup()
            .drawBehind {
                val fraction = if (!vertical && layoutDirection == LayoutDirection.Rtl) 1f - position else position
                val inset = CinematicTokens.SpacingTiny.toPx()
                val width = if (vertical) size.width else size.width / 2
                val height = if (vertical) size.height / 2 else size.height
                drawRoundRect(
                    themeColors.accent,
                    Offset(inset + if (vertical) 0f else width * fraction, inset + if (vertical) height * fraction else 0f),
                    Size(width - inset * 2, height - inset * 2),
                    CornerRadius(minOf(width, height) / 2 - inset),
                )
            }
        @Composable
        fun segment(choice: MediaMode, selected: Boolean, modifier: Modifier) {
            val anime = choice == MediaMode.ANIME
            val color by transition.animateColor(
                transitionSpec = { if (motion) CinematicTokens.selectionFeedbackTween() else snap() },
                label = "mediaLabel",
            ) { if (it == choice) themeColors.onAccent else CinematicTokens.TextSecondary }
            val iconScale by animateFloatAsState(
                targetValue = if (selected && motion) 1.08f else 1f,
                animationSpec = if (motion) {
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                } else {
                    snap()
                },
                label = "mediaIconScale",
            )
            val target = modifier.sizeIn(minWidth = if (vertical) 72.dp else 108.dp, minHeight = 48.dp)
                .selectable(selected, role = Role.RadioButton) { if (!selected) onSelect(choice) }
                .padding(horizontal = if (vertical) 8.dp else 16.dp, vertical = 8.dp)
            val icon = @Composable {
                Icon(
                    if (anime) Icons.Outlined.VideoLibrary else Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
            }
            val label = @Composable {
                Text(
                    stringResource(if (anime) AYMR.strings.label_anime else AYMR.strings.label_manga),
                    style = CinematicTokens.MetadataStyle, fontWeight = FontWeight.SemiBold, color = color,
                )
            }
            if (vertical) {
                Column(target, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    icon()
                    label()
                }
            } else {
                Row(target, Arrangement.spacedBy(CinematicTokens.SpacingSmall, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    icon()
                    label()
                }
            }
        }
        if (vertical) {
            Column(Modifier.height(IntrinsicSize.Max).width(IntrinsicSize.Max).then(track)) {
                MediaMode.entries.forEach { segment(it, it == mode, Modifier.weight(1f).fillMaxWidth()) }
            }
        } else {
            Box(Modifier.wrapContentSize().padding(horizontal = CinematicTokens.SpacingSmall), contentAlignment = Alignment.Center) {
                Row(Modifier.width(IntrinsicSize.Max).height(IntrinsicSize.Max).then(track)) {
                    MediaMode.entries.forEach { segment(it, it == mode, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }

    private fun isSelectedTab(tab: eu.kanade.presentation.util.Tab, current: cafe.adriel.voyager.navigator.tab.Tab): Boolean =
        tab::class == current::class || (tab == DiscoveryTab && current is SearchTab)

    @Composable
    internal fun YakusokuNavigationBar(
        tabs: List<eu.kanade.presentation.util.Tab>,
        currentTab: cafe.adriel.voyager.navigator.tab.Tab,
        onSelectTab: (eu.kanade.presentation.util.Tab) -> Unit,
        modifier: Modifier = Modifier,
        media: Transition<MediaMode>? = null,
    ) {
        val motionEnabled = cinematicMotionEnabled()
        val selectedIndex = tabs.indexOfFirst { isSelectedTab(it, currentTab) }.coerceAtLeast(0)
        val indicatorPosition by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = if (motionEnabled) {
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                )
            } else {
                snap()
            },
            label = "navPillIndicator",
        )
        val themeColors = eu.kanade.presentation.theme.CinematicTheme.colors
        val pillColor = themeColors.surface.copy(alpha = 0.92f)
        val pillBorder = remember { Color.White.copy(alpha = 0.08f) }
        val pillHighlight = themeColors.accent.copy(alpha = 0.16f)

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .shadow(
                        elevation = 12.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.45f),
                        spotColor = Color.Black.copy(alpha = 0.45f),
                    ),
                shape = CircleShape,
                color = pillColor,
                border = BorderStroke(1.dp, pillBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = FloatingNavPillVerticalPadding)
                        .selectableGroup()
                        .drawBehind {
                            if (tabs.isEmpty()) return@drawBehind
                            val count = tabs.size
                            val slotWidth = size.width / count
                            val visualIndex = if (layoutDirection == LayoutDirection.Rtl) {
                                (count - 1) - indicatorPosition
                            } else {
                                indicatorPosition
                            }
                            val insetX = 2.dp.toPx()
                            val insetY = 2.dp.toPx()
                            val pillWidth = (slotWidth - insetX * 2).coerceAtLeast(0f)
                            val pillHeight = (size.height - insetY * 2).coerceAtLeast(0f)
                            drawRoundRect(
                                color = pillHighlight,
                                topLeft = Offset(visualIndex * slotWidth + insetX, insetY),
                                size = Size(pillWidth, pillHeight),
                                cornerRadius = CornerRadius(pillHeight / 2f, pillHeight / 2f),
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val selected = isSelectedTab(tab, currentTab)
                        val active by animateColorAsState(
                            targetValue = if (selected) themeColors.accent else CinematicTokens.TextSecondary,
                            animationSpec = if (motionEnabled) CinematicTokens.selectionFeedbackTween() else snap(),
                            label = "navItemColor",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected && motionEnabled) 1.08f else 1f,
                            animationSpec = if (motionEnabled) {
                                spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                )
                            } else {
                                snap()
                            },
                            label = "navIconScale",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = FloatingNavPillHeight)
                                .clip(CircleShape)
                                .selectable(selected = selected, role = Role.Tab, onClick = { onSelectTab(tab) })
                                .semantics {
                                    this.selected = selected
                                    stateDescription = if (selected) "Selected" else "Not selected"
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        ) {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                            ) {
                                CompositionLocalProvider(LocalContentColor provides active) {
                                    MediaArtwork(tab, media) { NavigationIconItem(it) }
                                }
                            }
                            MediaArtwork(tab, media) { item ->
                                Text(
                                    text = item.options.title,
                                    style = CinematicTokens.MetadataStyle.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                    ),
                                    color = active,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun NavigationRailItem(tab: eu.kanade.presentation.util.Tab, media: Transition<MediaMode>? = null) {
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
            icon = { MediaArtwork(tab, media) { NavigationIconItem(it) } },
            label = {
                MediaArtwork(tab, media) { item ->
                    Text(
                        text = item.options.title,
                        style = CinematicTokens.MetadataStyle.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            alwaysShowLabel = true,
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .semantics {
                    this.role = Role.Tab
                    this.selected = selected
                },
            colors = NavigationRailItemDefaults.colors(
                indicatorColor = eu.kanade.presentation.theme.CinematicTheme.colors.accent.copy(alpha = 0.14f),
                selectedIconColor = eu.kanade.presentation.theme.CinematicTheme.colors.accent,
                selectedTextColor = eu.kanade.presentation.theme.CinematicTheme.colors.accent,
                unselectedIconColor = CinematicTokens.TextSecondary,
                unselectedTextColor = CinematicTokens.TextSecondary,
            ),
        )
    }

    @OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)
    @Composable
    private fun MediaArtwork(
        tab: eu.kanade.presentation.util.Tab,
        media: Transition<MediaMode>?,
        content: @Composable (eu.kanade.presentation.util.Tab) -> Unit,
    ) {
        val library = tab == AnimeLibraryTab || tab == MangaLibraryTab
        if (media == null || (!library && tab != ScheduleTab && tab != MangaUpdatesTab) || !cinematicMotionEnabled()) {
            content(tab)
            return
        }
        media.Crossfade(animationSpec = tween(200, 80, CinematicTokens.EasingStandard)) { mode ->
            val item = if (library) {
                if (mode == MediaMode.MANGA) MangaLibraryTab else AnimeLibraryTab
            } else {
                if (mode == MediaMode.MANGA) MangaUpdatesTab else ScheduleTab
            }
            Box(if (mode == media.targetState) Modifier else Modifier.clearAndSetSemantics {}) { content(item) }
        }
    }

    @Composable
    private fun NavigationIconItem(tab: eu.kanade.presentation.util.Tab) {
        BadgedBox(
            badge = {
                if (AnimeLibraryTab::class.isInstance(tab) || MangaUpdatesTab::class.isInstance(tab)) {
                    val isMangaUpdates = MangaUpdatesTab::class.isInstance(tab)
                    val count by produceState(initialValue = 0) {
                        val pref = Injekt.get<LibraryPreferences>()
                        val flow = if (isMangaUpdates) {
                            pref.newMangaUpdatesCount().changes()
                        } else {
                            pref.newAnimeUpdatesCount().changes()
                        }
                        flow.collectLatest {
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
                modifier = Modifier.size(24.dp),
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
        data object More : Tab
    }
}
