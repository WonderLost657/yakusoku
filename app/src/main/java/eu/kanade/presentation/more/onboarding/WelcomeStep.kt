package eu.kanade.presentation.more.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.R

@Composable
fun WelcomeStep(onNext: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, androidx.compose.ui.Alignment.CenterVertically),
    ) {
        Image(
            painter = painterResource(R.drawable.yakusoku_home_mark),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
        )
        Text("Yakusoku", style = CinematicTokens.ScreenHeadingStyle.copy(color = CinematicTokens.TextPrimary))
        Text(
            "Connect a streaming source and choose whether to track what you watch.",
            style = CinematicTokens.BodyMediumStyle,
            color = CinematicTokens.TextSecondary,
        )
        CinematicPrimaryButton(
            text = "Get started",
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
    }
}
