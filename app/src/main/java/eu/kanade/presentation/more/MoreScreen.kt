package eu.kanade.presentation.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.more.settings.screen.account.SettingsAccountScreen
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.ContextualTopBar
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import eu.kanade.tachiyomi.ui.setting.PlayerSettingsScreen
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.stats.StatsTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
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
    val accountStatus = when (val state = account) {
        is AuthState.Authenticated -> state.user.displayName ?: state.user.username
        is AuthState.FirebaseAuthenticated -> state.user.displayName ?: state.user.username
        is AuthState.BackendUnavailable -> "Sync unavailable"
        is AuthState.Error -> "Account needs attention"
        AuthState.Loading, AuthState.RestoringSession -> "Connecting"
        is AuthState.EmailVerificationPending -> "Email verification pending"
        AuthState.Guest -> "Sign in to sync across devices"
    }

    Column(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        ),
    ) {
        ContextualTopBar(title = "You")
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    Column {
                        Text(
                            profile?.libraryCount?.toString() ?: "–",
                            style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        )
                        Text("Saved anime", style = CinematicTokens.BodySmallStyle)
                    }
                    Column {
                        Text(
                            profile?.watchedCount?.toString() ?: "–",
                            style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        )
                        Text("Episodes watched in library", style = CinematicTokens.BodySmallStyle)
                    }
                }
            }
            item {
                HubRow("Viewing statistics", onClick = { navigator.push(StatsTab) })
            }
            item {
                Text("Taste profile", style = CinematicTokens.SectionHeadingStyle)
                val genres = profile?.genres
                val description = when {
                    genres == null -> "Loading your viewing preferences"
                    genres.isEmpty() -> "Your top genres appear as you watch and save anime."
                    else -> genres.joinToString(" · ")
                }
                Text(description, style = CinematicTokens.BodyMediumStyle, color = CinematicTokens.TextSecondary)
                HubRow("Personalization and data", "Manage recommendation feedback") {
                    navigator.push(SettingsDataScreen)
                }
            }
            item {
                HubRow("Account and sync", if (feedbackState.syncError) "Taste profile sync needs attention" else accountStatus) {
                    navigator.push(SettingsAccountScreen)
                }
                HubRow("Extensions", onClick = { navigator.push(ExtensionHubScreen()) })
                HubRow("Playback settings", onClick = { navigator.push(PlayerSettingsScreen(mainSettings = true)) })
                HubRow("Backup and restore", onClick = { navigator.push(SettingsDataScreen) })
                HubRow("All settings", onClick = { navigator.push(SettingsScreen()) })
            }
        }
    }
}

@Composable
private fun HubRow(title: String, detail: String? = null, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, style = CinematicTokens.LabelLargeStyle) },
        supportingContent = detail?.let { { Text(it, style = CinematicTokens.BodySmallStyle) } },
        trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
