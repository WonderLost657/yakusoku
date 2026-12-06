package eu.kanade.presentation.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.BarChart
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.more.settings.screen.account.SettingsAccountScreen
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import eu.kanade.tachiyomi.ui.player.StreamLanguage
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.stats.StatsTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.presentation.core.util.collectAsState as collectPrefAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private data class ViewingProfile(
    val libraryCount: Int,
    val watchedCount: Long,
    val genres: List<String>,
)

@Composable
fun MoreScreen() {
    val navigator = LocalNavigator.currentOrThrow
    val auth = remember { Injekt.get<AuthManager>() }
    val feedback = remember { Injekt.get<FeedbackRepository>() }
    val account by auth.state.collectAsState()
    val feedbackState by feedback.state.collectAsState()
    val profileFlow = remember(feedback) {
        val engine = LocalAnimeRecommendationEngine()
        combine(
            Injekt.get<GetLibraryAnime>().subscribe(),
            Injekt.get<GetAnimeHistory>().subscribe(""),
            feedback.state,
        ) { entries, history, state ->
            val library = entries.distinctBy { it.id }
            val taste = engine.buildTasteProfile(
                library = library,
                history = history,
                localAnimeById = library.associate { it.id to it.anime },
                feedback = state.document.records.values,
                remoteModels = state.document.remoteModels.filterKeys { it != feedback.deviceId }.values,
            )
            ViewingProfile(
                libraryCount = library.size,
                watchedCount = library.sumOf { it.seenCount },
                genres = taste.positiveGenreWeights.entries
                    .filter { it.value > 0 }
                    .sortedByDescending { it.value }
                    .take(5)
                    .map { it.key.replaceFirstChar(Char::titlecase) },
            )
        }.flowOn(Dispatchers.Default)
    }
    val profile by profileFlow.collectAsState(initial = null)
    val playerPreferences = remember { Injekt.get<PlayerPreferences>() }
    val preferredLang by playerPreferences.preferredStreamLanguage().collectPrefAsState()
    val preferredLangLabel = when (preferredLang) {
        StreamLanguage.EnglishDub -> "English dub preference"
        StreamLanguage.JapaneseSub -> "Japanese sub preference"
        StreamLanguage.OtherLanguage -> "Other language preference"
    }
    val (displayName, accountSubtitle) = when (val state = account) {
        is AuthState.Authenticated -> (state.user.displayName ?: state.user.username) to "Signed in · Sync enabled"
        is AuthState.FirebaseAuthenticated -> (state.user.displayName ?: state.user.username) to "Signed in · Sync enabled"
        is AuthState.BackendUnavailable -> "Account" to "Sync unavailable"
        is AuthState.Error -> "Account" to "Account needs attention"
        AuthState.Loading, AuthState.RestoringSession -> "Connecting" to "Restoring account session"
        is AuthState.EmailVerificationPending -> "Account" to "Email verification pending"
        AuthState.Guest -> "Guest" to "Sign in optionally to sync library and taste"
    }
    val avatarInitial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "G"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
    ) {
        Text(
            text = "You",
            style = MaterialTheme.typography.headlineLarge.copy(
                fontWeight = FontWeight.Bold,
                color = CinematicTokens.TextPrimary,
            ),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "profile_summary") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { navigator.push(SettingsAccountScreen) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp).clip(CircleShape),
                            shape = CircleShape,
                            color = CinematicTokens.Surface,
                            border = BorderStroke(1.dp, CinematicTokens.Divider),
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
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    ) {
                        Text(
                            text = profile?.libraryCount?.toString() ?: "–",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                color = CinematicTokens.TextPrimary,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        Text(
                            text = "Saved anime",
                            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    VerticalDivider(
                        modifier = Modifier.height(74.dp),
                        color = CinematicTokens.Divider,
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    ) {
                        Text(
                            text = profile?.watchedCount?.toString() ?: "–",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                color = CinematicTokens.TextPrimary,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        Text(
                            text = "Episodes watched",
                            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                HorizontalDivider(color = CinematicTokens.Divider)
            }
            item(key = "hub_rows") {
                HubRow(
                    icon = Icons.Outlined.BarChart,
                    title = "Viewing statistics",
                    detail = "Watch duration, completed titles, trackers",
                    onClick = { navigator.push(StatsTab) },
                )
                val genresText = profile?.genres?.take(2)?.joinToString(", ")?.takeIf { it.isNotBlank() }
                val tasteDetail = listOfNotNull(genresText, preferredLangLabel).joinToString(", ")
                HubRow(
                    icon = Icons.Outlined.Tune,
                    title = "Taste profile",
                    detail = tasteDetail,
                    onClick = { navigator.push(TasteProfileScreen) },
                )
                HubRow(
                    icon = Icons.Outlined.History,
                    title = "Watch history",
                    detail = "Resume recent episodes by date",
                    onClick = { navigator.push(WatchHistoryScreen) },
                )
                HubRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Personalization settings",
                    detail = "Recommendation signals and feedback",
                    onClick = { navigator.push(TasteProfileScreen) },
                )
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
                    icon = Icons.Outlined.Extension,
                    title = "Extension Hub",
                    detail = "Installed sources and repositories",
                    onClick = { navigator.push(ExtensionHubScreen()) },
                )
                HubRow(
                    icon = Icons.Outlined.Backup,
                    title = "Backup and restore",
                    detail = "Local library snapshots",
                    onClick = { navigator.push(SettingsDataScreen) },
                )
                HubRow(
                    icon = Icons.Outlined.Settings,
                    title = "Settings",
                    detail = "Appearance, playback, privacy, about",
                    onClick = { navigator.push(SettingsScreen()) },
                )
            }
        }
    }
}

@Composable
private fun HubRow(
    icon: ImageVector,
    title: String,
    detail: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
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
                style = MaterialTheme.typography.bodyLarge.copy(color = CinematicTokens.TextPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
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
            modifier = Modifier.size(20.dp),
        )
    }
    HorizontalDivider(color = CinematicTokens.Divider)
}
