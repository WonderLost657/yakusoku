package eu.kanade.presentation.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.ui.MediaMode
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.more.settings.screen.SettingsReaderScreen
import eu.kanade.presentation.more.settings.screen.account.SettingsAccountScreen
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalFloatingPillPadding
import eu.kanade.presentation.theme.cinematicPressScale
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.history.manga.MangaReadingHistoryScreen
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.stats.StatsTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private data class ViewingProfile(
    val animeLibraryCount: Int,
    val watchedEpisodesCount: Long,
    val mangaLibraryCount: Int,
    val chaptersReadCount: Long,
)

@Composable
fun MoreScreen() {
    val navigator = LocalNavigator.currentOrThrow
    val auth = remember { Injekt.get<AuthManager>() }
    val feedback = remember { Injekt.get<FeedbackRepository>() }
    val uiPreferences = remember { Injekt.get<UiPreferences>() }
    val account by auth.state.collectAsState()
    val feedbackState by feedback.state.collectAsState()
    val mediaMode by uiPreferences.mediaMode().changes().collectAsState(initial = uiPreferences.mediaMode().get())
    val profileFlow = remember {
        combine(
            Injekt.get<GetLibraryAnime>().subscribe(),
            Injekt.get<GetAnimeHistory>().subscribe(""),
            Injekt.get<GetLibraryManga>().subscribe(),
        ) { animeEntries, _, mangaEntries ->
            val animeLibrary = animeEntries.distinctBy { it.id }
            val mangaLibrary = mangaEntries.distinctBy { it.id }
            ViewingProfile(
                animeLibraryCount = animeLibrary.size,
                watchedEpisodesCount = animeLibrary.sumOf { it.seenCount },
                mangaLibraryCount = mangaLibrary.size,
                chaptersReadCount = mangaLibrary.sumOf { it.readCount },
            )
        }.flowOn(Dispatchers.Default)
    }
    val profile by profileFlow.collectAsState(initial = null)
    val (displayName, accountSubtitle) = when (val state = account) {
        is AuthState.Authenticated -> (state.user.displayName ?: state.user.username) to "Signed in"
        is AuthState.FirebaseAuthenticated -> (state.user.displayName ?: state.user.username) to "Signed in"
        is AuthState.BackendUnavailable -> "Account" to "Sync unavailable"
        is AuthState.Error -> "Account" to "Account needs attention"
        AuthState.Loading, AuthState.RestoringSession -> "Connecting" to "Restoring account session"
        is AuthState.EmailVerificationPending -> "Account" to "Email verification pending"
        AuthState.Guest -> "Guest" to "Sign in optionally to sync library and taste"
    }
    val avatarInitial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "G"
    val maxWidth = recommendedContentMaxWidth()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTheme.colors.canvas)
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
            Text(
                text = "You",
                style = CinematicTokens.ScreenHeadingStyle.copy(color = CinematicTokens.TextPrimary),
                modifier = Modifier.padding(
                    horizontal = CinematicTokens.OuterMarginPhone,
                    vertical = 12.dp,
                ),
            )
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp + LocalFloatingPillPadding.current)) {
                item(key = "profile_summary") {
                    val profileSource = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .cinematicPressScale(profileSource)
                            .clickable(
                                interactionSource = profileSource,
                                indication = androidx.compose.foundation.LocalIndication.current,
                            ) { navigator.push(SettingsAccountScreen) }
                            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Surface(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape),
                                shape = CircleShape,
                                color = CinematicTheme.colors.surface,
                                border = BorderStroke(1.dp, CinematicTheme.colors.divider),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = avatarInitial,
                                        style = MaterialTheme.typography.headlineSmall.copy(color = CinematicTokens.TextPrimary),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.headlineSmall.copy(color = CinematicTokens.TextPrimary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = accountSubtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = CinematicTokens.TextSecondary,
                        )
                    }
                }
                item(key = "stats_strip") {
                    HorizontalDivider(color = CinematicTokens.Divider)
                    val primaryMetricValue = if (mediaMode == MediaMode.MANGA) {
                        profile?.mangaLibraryCount?.toString()
                    } else {
                        profile?.animeLibraryCount?.toString()
                    }
                    val primaryMetricLabel = if (mediaMode == MediaMode.MANGA) "Saved manga" else "Saved anime"
                    val secondaryMetricValue = if (mediaMode == MediaMode.MANGA) {
                        profile?.chaptersReadCount?.toString()
                    } else {
                        profile?.watchedEpisodesCount?.toString()
                    }
                    val secondaryMetricLabel = if (mediaMode == MediaMode.MANGA) "Chapters read" else "Episodes watched"

                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 16.dp),
                        ) {
                            Text(
                                text = primaryMetricValue ?: "–",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    color = CinematicTokens.TextPrimary,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                            Text(
                                text = primaryMetricLabel,
                                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        VerticalDivider(
                            modifier = Modifier.heightIn(min = 74.dp),
                            color = CinematicTokens.Divider,
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 16.dp),
                        ) {
                            Text(
                                text = secondaryMetricValue ?: "–",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    color = CinematicTokens.TextPrimary,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                            Text(
                                text = secondaryMetricLabel,
                                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = CinematicTokens.Divider)
                }

                if (mediaMode == MediaMode.MANGA) {
                    item(key = "hub_reading") {
                        ReadingHubSection(
                            onOpenHistory = { navigator.push(MangaReadingHistoryScreen()) },
                            onOpenPreferences = { navigator.push(SettingsReaderScreen) },
                        )
                    }
                    item(key = "hub_viewing") {
                        AnimeViewingHubSection(
                            onOpenStats = { navigator.push(StatsTab) },
                            onOpenPersonalization = { navigator.push(PersonalizationSettingsScreen) },
                            onOpenWatchHistory = { navigator.push(WatchHistoryScreen) },
                        )
                    }
                } else {
                    item(key = "hub_viewing") {
                        AnimeViewingHubSection(
                            onOpenStats = { navigator.push(StatsTab) },
                            onOpenPersonalization = { navigator.push(PersonalizationSettingsScreen) },
                            onOpenWatchHistory = { navigator.push(WatchHistoryScreen) },
                        )
                    }
                    item(key = "hub_reading") {
                        ReadingHubSection(
                            onOpenHistory = { navigator.push(MangaReadingHistoryScreen()) },
                            onOpenPreferences = { navigator.push(SettingsReaderScreen) },
                        )
                    }
                }

                item(key = "hub_account") {
                    HubSectionLabel("ACCOUNT & DATA")
                    HubRow(
                        icon = Icons.Outlined.CloudSync,
                        title = "Account and Firebase sync",
                        detail = if (feedbackState.syncError) {
                            "Taste profile sync needs attention"
                        } else {
                            "Optional cloud sync and backup"
                        },
                        onClick = { navigator.push(SettingsAccountScreen) },
                    )
                    HubRow(
                        icon = Icons.Outlined.Backup,
                        title = "Backup and restore",
                        detail = "Local library snapshots",
                        onClick = { navigator.push(SettingsDataScreen) },
                    )
                }
                item(key = "hub_app") {
                    HubSectionLabel("APP")
                    HubRow(
                        icon = Icons.Outlined.Extension,
                        title = "Extension Hub",
                        detail = "Installed sources and repositories",
                        onClick = { navigator.push(ExtensionHubScreen(startManga = mediaMode == MediaMode.MANGA)) },
                    )
                    HubRow(
                        icon = Icons.Outlined.Settings,
                        title = "Settings",
                        detail = "Appearance, playback, reader, privacy, about",
                        onClick = { navigator.push(SettingsScreen()) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadingHubSection(
    onOpenHistory: () -> Unit,
    onOpenPreferences: () -> Unit,
) {
    HubSectionLabel("READING")
    HubRow(
        icon = Icons.Outlined.History,
        title = "Reading history",
        detail = "Recently read manga chapters and resume points",
        onClick = onOpenHistory,
    )
    HubRow(
        icon = Icons.AutoMirrored.Outlined.MenuBook,
        title = "Reading preferences",
        detail = "Global reader layout, navigation, and gestures",
        onClick = onOpenPreferences,
    )
}

@Composable
private fun AnimeViewingHubSection(
    onOpenStats: () -> Unit,
    onOpenPersonalization: () -> Unit,
    onOpenWatchHistory: () -> Unit,
) {
    HubSectionLabel("ANIME")
    HubRow(
        icon = Icons.Outlined.BarChart,
        title = "Anime statistics",
        detail = "Anime viewing patterns, playback, taste, and data health",
        onClick = onOpenStats,
    )
    HubRow(
        icon = Icons.Outlined.Tune,
        title = "Personalization settings",
        detail = "Anime and manga preferences, inferred taste, and discovery controls",
        onClick = onOpenPersonalization,
    )
    HubRow(
        icon = Icons.Outlined.History,
        title = "Watch history",
        detail = "Grouped anime titles with playback sessions",
        onClick = onOpenWatchHistory,
    )
}

@Composable
private fun HubSectionLabel(text: String) {
    Text(
        text = text,
        style = CinematicTokens.OverlineStyle,
        color = CinematicTheme.colors.accent,
        modifier = Modifier.padding(start = CinematicTokens.OuterMarginPhone, end = CinematicTokens.OuterMarginPhone, top = 20.dp, bottom = 6.dp),
    )
}

@Composable
private fun HubRow(
    icon: ImageVector,
    title: String,
    detail: String? = null,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .cinematicPressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = CinematicTokens.AnimeTitleMediumStyle.copy(color = CinematicTokens.TextPrimary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
    HorizontalDivider(color = CinematicTokens.Divider)
}
