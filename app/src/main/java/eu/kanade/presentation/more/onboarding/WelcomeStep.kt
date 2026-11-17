package eu.kanade.presentation.more.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.more.settings.screen.account.AuthScreen
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.R
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha

internal class WelcomeStep(
    private val onRestoreBackup: () -> Unit,
) : OnboardingStep {

    override val isComplete: Boolean = true

    @Composable
    override fun Content() {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_yakusoku_logo),
                        contentDescription = "Yakusoku Official Logo",
                        modifier = Modifier.size(136.dp),
                    )
                }

                Text(
                    text = "Welcome to Yakusoku",
                    style = CinematicTokens.brandHeadingStyle(),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Text(
                    text = "— 約束 —",
                    style = CinematicTokens.brandJapaneseSubtitleStyle(),
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                )
            }

            Text(
                text = "Your standalone cinematic anime streaming application featuring extensible catalog sources, AniList tracking, and local library management.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.secondaryItemAlpha(),
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            FeatureItem(
                icon = Icons.Outlined.VideoLibrary,
                title = "High-Quality Anime Streaming",
                description = "Cinematic streaming powered by extensible sources with native MPV hardware-accelerated playback.",
            )

            FeatureItem(
                icon = Icons.Outlined.CalendarMonth,
                title = "Airing Schedules & Rich Metadata",
                description = "Weekly release calendar, AniList progress synchronization, and season-grouped search results.",
            )

            FeatureItem(
                icon = Icons.Outlined.CollectionsBookmark,
                title = "Personal Library",
                description = "Track watch progress, organize favorites into categories, and receive smart local recommendations.",
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            val navigator = LocalNavigator.currentOrThrow
            Column(
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
            ) {
                Text(
                    text = "Yakusoku Account",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Sign in or create an account to sync your profile, or continue as a guest with full local capabilities.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.secondaryItemAlpha(),
                )
                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = MaterialTheme.padding.extraSmall),
                    onClick = { navigator.push(AuthScreen()) },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = MaterialTheme.padding.extraSmall),
                    )
                    Text("Sign In or Register")
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
            ) {
                Text(
                    text = "Returning User?",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Restore an existing backup to recover your library, categories, and viewing progress.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.secondaryItemAlpha(),
                )
                OutlinedButton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = MaterialTheme.padding.extraSmall),
                    onClick = onRestoreBackup,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Storage,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = MaterialTheme.padding.extraSmall),
                    )
                    Text(stringResource(MR.strings.pref_restore_backup))
                }
            }
        }
    }

    @Composable
    private fun FeatureItem(
        icon: ImageVector,
        title: String,
        description: String,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(24.dp)
                    .padding(top = 2.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.secondaryItemAlpha(),
                )
            }
        }
    }
}
