package eu.kanade.presentation.more.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun OnboardingCompleteStep(
    onFinish: () -> Unit,
) {
    val trackPreferences = remember { Injekt.get<TrackPreferences>() }
    val trackerManager = remember { Injekt.get<TrackerManager>() }
    val getAnimeExtensionStores = remember { Injekt.get<GetAnimeExtensionStores>() }
    val extensionManager = remember { Injekt.get<AnimeExtensionManager>() }

    val activeTrackerId by trackPreferences.activeTrackerId().changes()
        .collectAsState(trackPreferences.activeTrackerId().get())
    val stores by getAnimeExtensionStores.subscribe().collectAsState(emptyList())
    val installedExtensions by extensionManager.installedExtensionsFlow.collectAsState()

    val trackerName = remember(activeTrackerId) {
        if (activeTrackerId == TrackerManager.TRACKER_ID_DISABLED ||
            activeTrackerId == TrackerManager.TRACKER_ID_NOT_CONFIGURED
        ) {
            "Tracking skipped"
        } else {
            trackerManager.get(activeTrackerId)?.name ?: "Tracker connected"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas)
            .padding(24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.weight(0.5f))

            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = CinematicTokens.AccentGold,
                modifier = Modifier.size(72.dp),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Setup complete",
                style = CinematicTokens.ScreenHeadingStyle,
                fontWeight = FontWeight.Bold,
                color = CinematicTokens.TextPrimary,
                textAlign = TextAlign.Center,
            )

            Text(
                text = "You can change these choices in Settings.",
                style = CinematicTokens.BodyLargeStyle,
                color = CinematicTokens.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 32.dp),
            )

            Surface(
                shape = CinematicTokens.ShapeCard,
                color = CinematicTokens.Surface,
                border = BorderStroke(1.dp, CinematicTokens.Divider),
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Your setup",
                        style = CinematicTokens.AnimeTitleSmallStyle,
                        fontWeight = FontWeight.Bold,
                        color = CinematicTokens.AccentGold,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TrackChanges,
                            contentDescription = null,
                            tint = CinematicTokens.AccentGold,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.size(12.dp))
                        Column {
                            Text(
                                text = "Tracking service",
                                style = CinematicTokens.LabelTagStyle,
                                color = CinematicTokens.TextSecondary,
                            )
                            Text(
                                text = trackerName,
                                style = CinematicTokens.BodyMediumStyle,
                                fontWeight = FontWeight.SemiBold,
                                color = CinematicTokens.TextPrimary,
                            )
                        }
                    }

                    HorizontalDivider(color = CinematicTokens.Divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storefront,
                            contentDescription = null,
                            tint = CinematicTokens.AccentGold,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.size(12.dp))
                        Column {
                            Text(
                                text = "Extension Stores",
                                style = CinematicTokens.LabelTagStyle,
                                color = CinematicTokens.TextSecondary,
                            )
                            Text(
                                text =
                                if (stores.isEmpty()) "None configured" else "${stores.size} store(s) configured",
                                style = CinematicTokens.BodyMediumStyle.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = CinematicTokens.TextPrimary,
                            )
                        }
                    }

                    HorizontalDivider(color = CinematicTokens.Divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Extension,
                            contentDescription = null,
                            tint = CinematicTokens.AccentGold,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.size(12.dp))
                        Column {
                            Text(
                                text = "Anime Extensions",
                                style = CinematicTokens.LabelTagStyle,
                                color = CinematicTokens.TextSecondary,
                            )
                            Text(
                                text =
                                if (installedExtensions
                                        .isEmpty()
                                ) {
                                    "None installed"
                                } else {
                                    "${installedExtensions.size} extension(s) " +
                                        "installed"
                                },
                                style = CinematicTokens.BodyMediumStyle.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = CinematicTokens.TextPrimary,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            CinematicPrimaryButton(
                text = "Enter Yakusoku",
                onClick = onFinish,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
            )
        }
    }
}
