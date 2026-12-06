package eu.kanade.tachiyomi.ui.more

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.onboarding.ExtensionInstallationStep
import eu.kanade.presentation.more.onboarding.ExtensionStoreSetupStep
import eu.kanade.presentation.more.onboarding.OnboardingCompleteStep
import eu.kanade.presentation.more.onboarding.TrackerSelectionStep
import eu.kanade.presentation.more.onboarding.WelcomeStep
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

const val GETTING_STARTED_URL = "https://aniyomi.org/docs/guides/getting-started"

class YakusokuOnboardingScreen(
    val uniqueId: String = java.util.UUID.randomUUID().toString(),
) : Screen() {

    override val key: ScreenKey = "YakusokuOnboardingScreen_$uniqueId"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val basePreferences = remember { Injekt.get<BasePreferences>() }

        // We persist the current step to preferences so process death doesn't reset it
        val preferenceStore = remember { Injekt.get<PreferenceStore>() }
        val onboardingStepPref = remember {
            preferenceStore.getInt("onboarding_current_step", 0)
        }
        val currentStep by onboardingStepPref.changes().collectAsState(onboardingStepPref.get())

        val finishOnboarding: () -> Unit = {
            basePreferences.shownOnboardingFlow().set(true)
            basePreferences.onboardingState().set(2 /* COMPLETED */)
            onboardingStepPref.delete()
            if (navigator.canPop && navigator.items.size > 1) {
                navigator.popUntilRoot()
            } else {
                navigator.replaceAll(HomeScreen)
            }
        }

        BackHandler(enabled = true) {
            if (currentStep > 0) {
                onboardingStepPref.set(currentStep - 1)
            } else {
                if (navigator.canPop && navigator.items.size > 1) {
                    navigator.pop()
                } else {
                    (context as? Activity)?.finish()
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .safeDrawingPadding(),
        ) {
            val stepLabels = listOf("Welcome", "Tracking", "Repositories", "Extensions", "Ready")
            val stepLabel = stepLabels.getOrNull(currentStep)
            if (stepLabel != null) {
                Text(
                    text = "${currentStep + 1} of ${stepLabels.size} · $stepLabel",
                    style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                    color = CinematicTokens.TextSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                )
                LinearProgressIndicator(
                    progress = { (currentStep + 1f) / stepLabels.size },
                    color = CinematicTokens.AccentGold,
                    trackColor = CinematicTokens.Divider,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .padding(horizontal = 24.dp),
                )
            }
            Box(Modifier.weight(1f)) {
                when (currentStep) {
                    0 -> WelcomeStep(onNext = { onboardingStepPref.set(1) })
                    1 -> TrackerSelectionStep(onNext = { onboardingStepPref.set(2) })
                    2 -> ExtensionStoreSetupStep(onNext = { onboardingStepPref.set(3) })
                    3 -> ExtensionInstallationStep(
                        onNext = { onboardingStepPref.set(4) },
                        onGoToStoreSetup = { onboardingStepPref.set(2) },
                    )
                    4 -> OnboardingCompleteStep(onFinish = finishOnboarding)
                    else -> LaunchedEffect(Unit) { finishOnboarding() }
                }
            }
        }
    }
}
