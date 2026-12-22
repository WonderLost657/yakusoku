package eu.kanade.presentation.more.onboarding

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.track.components.TrackLogoIcon
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.AnilistApi
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi
import eu.kanade.tachiyomi.data.track.shikimori.ShikimoriApi
import eu.kanade.tachiyomi.ui.setting.track.TrackerLoginSession
import eu.kanade.tachiyomi.util.system.openInBrowser
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun TrackerSelectionStep(onNext: () -> Unit) {
    val context = LocalContext.current
    val trackerManager = remember { Injekt.get<TrackerManager>() }
    val trackPreferences = remember { Injekt.get<TrackPreferences>() }
    val activeTrackerId by trackPreferences.activeTrackerId().changes().collectAsState(
        trackPreferences.activeTrackerId().get(),
    )

    // The four primary supported tracker providers
    val supportedTrackers = remember {
        listOf(
            trackerManager.aniList,
            trackerManager.myAnimeList,
            trackerManager.kitsu,
            trackerManager.shikimori,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas)
            .padding(24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            Spacer(modifier = Modifier.size(20.dp))

            Text(
                text = "Connect Tracking",
                style = CinematicTokens.HeadlineMediumStyle,
                fontWeight = FontWeight.Bold,
                color = CinematicTokens.TextPrimary,
            )

            Text(
                text = "Select your preferred tracking service to keep your watch history in sync.",
                style = CinematicTokens.BodyLargeStyle,
                color = CinematicTokens.TextSecondary,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(supportedTrackers) { tracker ->
                    val isLoggedIn by tracker.isLoggedInFlow.collectAsState(tracker.isLoggedIn)
                    val isActive = activeTrackerId == tracker.id

                    Surface(
                        shape = CinematicTokens.ShapeCard,
                        color = CinematicTokens.Surface,
                        border = BorderStroke(
                            1.dp,
                            if (isActive) CinematicTokens.AccentGold else CinematicTokens.Divider,
                        ),
                        shadowElevation = 0.dp,
                        onClick = {
                            if (!isLoggedIn) {
                                // Launch browser authentication
                                val authUrl: Uri = when (tracker.id) {
                                    TrackerManager.ANILIST -> AnilistApi.authUrl()
                                    1L -> MyAnimeListApi.authUrl() // MYANIMELIST
                                    TrackerManager.KITSU -> Uri.EMPTY
                                    4L -> ShikimoriApi.authUrl() // SHIKIMORI
                                    else -> Uri.EMPTY
                                }
                                if (authUrl != Uri.EMPTY) {
                                    context.openInBrowser(
                                        TrackerLoginSession.begin(context, authUrl, "${tracker.name.lowercase()}-auth"),
                                        forceDefaultBrowser = true,
                                    )
                                }
                            } else {
                                trackPreferences.activeTrackerId().set(tracker.id)
                            }
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackLogoIcon(tracker)

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 16.dp),
                            ) {
                                Text(
                                    text = tracker.name,
                                    style = CinematicTokens.TitleMediumStyle,
                                    color = CinematicTokens.TextPrimary,
                                )
                                Text(
                                    text = if (isLoggedIn) "Connected" else "Not connected",
                                    style = CinematicTokens.BodySmallStyle,
                                    color = if (isActive ||
                                        isLoggedIn
                                    ) {
                                        CinematicTokens.AccentGold
                                    } else {
                                        CinematicTokens.TextSecondary
                                    },
                                )
                            }

                            if (isActive) {
                                Icon(
                                    imageVector = Icons.Outlined.Done,
                                    contentDescription = "Active",
                                    tint = CinematicTokens.AccentGold,
                                )
                            }
                        }
                    }
                }
            }

            // Always visible, always highlighted, always enabled primary button
            CinematicPrimaryButton(
                text = "Continue",
                onClick = {
                    if (activeTrackerId == TrackerManager.TRACKER_ID_NOT_CONFIGURED) {
                        trackPreferences.activeTrackerId().set(TrackerManager.TRACKER_ID_DISABLED)
                    }
                    onNext()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            )

            Text(
                text = "Tracking is optional. You can connect an account later in Settings.",
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 16.dp),
            )
        }
    }
}
