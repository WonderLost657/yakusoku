package eu.kanade.tachiyomi.ui.more

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.settings.screen.account.ProfileTransferScreen
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.profile.LocalProfilePreferences
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

const val GETTING_STARTED_URL = "https://aniyomi.org/docs/guides/getting-started"
private const val TOTAL_STEPS = 4
private const val KEY_INTRO_PAGE = "intro_page"
private const val KEY_INTRO_PROFILE_NAME = "intro_profile_name"

internal fun prepareIntroduction(store: PreferenceStore, originalProfile: Boolean) {
    val state = store.getInt(Preference.appStateKey("onboarding_state"), 0)
    val complete = store.getBoolean(Preference.appStateKey("onboarding_complete"), false)
    if (complete.get() || state.get() != 0) return
    val existing = store.getInt(Preference.appStateKey("last_version_code"), 0).get() > 0
    if (existing || !originalProfile) {
        complete.set(true)
        state.set(3)
        store.getBoolean(Preference.appStateKey("account_invitation_seen"), false).set(true)
    } else {
        state.set(1)
    }
}

internal fun isValidOnboardingProfileName(rawName: String): Boolean = rawName.trim().isNotEmpty()

class YakusokuOnboardingScreen(private val help: Boolean = false) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val store = remember { Injekt.get<PreferenceStore>() }
        val profilePrefs = remember {
            runCatching { Injekt.get<LocalProfilePreferences>() }.getOrNull() ?: LocalProfilePreferences(store)
        }
        val stepPref = remember { store.getInt(Preference.appStateKey(KEY_INTRO_PAGE), 0) }
        val nameDraftPref = remember { store.getString(Preference.appStateKey(KEY_INTRO_PROFILE_NAME), "") }
        val scope = rememberCoroutineScope()
        val colors = CinematicTheme.colors
        val shapes = CinematicTheme.shapes
        val motionEnabled = cinematicMotionEnabled()

        var page by remember { mutableIntStateOf(if (help) 0 else stepPref.get().coerceIn(0, TOTAL_STEPS - 1)) }
        var profileNameDraft by remember { mutableStateOf(if (help) "" else nameDraftPref.get()) }
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }

        val canProceedName = help || isValidOnboardingProfileName(profileNameDraft)

        fun move(next: Int) {
            val bounded = next.coerceIn(0, TOTAL_STEPS - 1)
            page = bounded
            failed = false
            if (!help) stepPref.set(bounded)
        }

        fun finish(openImport: Boolean, saveName: Boolean) {
            if (busy) return
            if (saveName && !help && !isValidOnboardingProfileName(profileNameDraft)) {
                move(1)
                return
            }
            busy = true
            failed = false
            scope.launch {
                try {
                    if (saveName) {
                        profilePrefs.setProfileName(profileNameDraft.trim())
                    }
                    val base = Injekt.get<BasePreferences>()
                    base.accountInvitationSeen().set(true)
                    base.shownOnboardingFlow().set(true)
                    base.onboardingState().set(2)
                    nameDraftPref.delete()
                    stepPref.delete()
                    if (navigator.canPop) navigator.popUntilRoot() else navigator.replaceAll(HomeScreen)
                    if (openImport) navigator.push(ProfileTransferScreen(autoStartImport = true))
                } catch (_: Exception) {
                    failed = true
                    busy = false
                }
            }
        }

        BackHandler(page > 0 || busy) { if (!busy) move(page - 1) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 20.dp),
            ) {
                StepIndicatorRow(
                    currentStep = page,
                    totalSteps = TOTAL_STEPS,
                    motionEnabled = motionEnabled,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))

                AnimatedContent(
                    targetState = page,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    transitionSpec = {
                        if (motionEnabled) {
                            val forward = targetState >= initialState
                            val enter =
                                fadeIn(
                                    tween(CinematicTokens.DurationTabMs, easing = CinematicTokens.EasingDecelerate),
                                ) +
                                    slideInHorizontally(
                                        tween(CinematicTokens.DurationTabMs, easing = CinematicTokens.EasingDecelerate),
                                    ) { width ->
                                        if (forward) width / 8 else -width / 8
                                    }
                            val exit =
                                fadeOut(
                                    tween(
                                        CinematicTokens.DurationSelectionMs,
                                        easing = CinematicTokens.EasingAccelerate,
                                    ),
                                ) +
                                    slideOutHorizontally(
                                        tween(
                                            CinematicTokens.DurationSelectionMs,
                                            easing = CinematicTokens.EasingAccelerate,
                                        ),
                                    ) { width ->
                                        if (forward) -width / 8 else width / 8
                                    }
                            enter togetherWith exit
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "onboardingStepTransition",
                ) { activePage ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = if (activePage == 0) Alignment.CenterHorizontally else Alignment.Start,
                    ) {
                        when (activePage) {
                            0 -> IntroStepContent()
                            1 -> ProfileNameStepContent(
                                value = profileNameDraft,
                                readOnly = help,
                                onValueChange = { updated ->
                                    if (updated.length <= LocalProfilePreferences.MAX_PROFILE_NAME_LENGTH) {
                                        profileNameDraft = updated
                                        if (!help) nameDraftPref.set(updated)
                                    }
                                },
                            )
                            2 -> ExtensionsStepContent()
                            else -> LocalProfileStepContent()
                        }

                        if (failed) {
                            Spacer(Modifier.height(12.dp))
                            Surface(
                                shape = shapes.card,
                                color = colors.surface,
                                border = BorderStroke(1.dp, CinematicTokens.Error.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.intro_failed),
                                    style = CinematicTokens.BodySmallStyle,
                                    color = CinematicTokens.TextPrimary,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }

                        if (busy) {
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.accent,
                                trackColor = colors.divider,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (page) {
                        0 -> {
                            CinematicPrimaryButton(
                                text = stringResource(R.string.intro_start),
                                onClick = { move(1) },
                                enabled = !busy,
                                shape = shapes.button,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = CinematicTokens.ControlTouchTarget),
                            )
                            if (!help) {
                                CinematicTextButton(
                                    text = stringResource(R.string.intro_login),
                                    onClick = { finish(openImport = true, saveName = false) },
                                    enabled = !busy,
                                    contentColor = colors.accentText,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = CinematicTokens.ControlTouchTarget),
                                )
                            }
                        }
                        1 -> {
                            CinematicPrimaryButton(
                                text = stringResource(R.string.intro_next),
                                onClick = { move(2) },
                                enabled = canProceedName && !busy,
                                shape = shapes.button,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = CinematicTokens.ControlTouchTarget),
                            )
                        }
                        2 -> {
                            CinematicPrimaryButton(
                                text = stringResource(R.string.intro_open_extensions),
                                onClick = { navigator.push(ExtensionHubScreen()) },
                                enabled = !busy,
                                shape = shapes.button,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = CinematicTokens.ControlTouchTarget),
                            )
                            CinematicTextButton(
                                text = stringResource(R.string.intro_add_later),
                                onClick = { move(3) },
                                enabled = !busy,
                                contentColor = colors.accentText,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = CinematicTokens.ControlTouchTarget),
                            )
                        }
                        else -> {
                            CinematicPrimaryButton(
                                text = stringResource(if (help) R.string.intro_close else R.string.intro_finish),
                                onClick = {
                                    if (help) navigator.pop() else finish(openImport = false, saveName = true)
                                },
                                enabled = !busy,
                                shape = shapes.button,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = CinematicTokens.ControlTouchTarget),
                            )
                        }
                    }

                    if (page > 0) {
                        CinematicTextButton(
                            text = stringResource(R.string.intro_back),
                            onClick = { move(page - 1) },
                            enabled = !busy,
                            contentColor = CinematicTokens.TextSecondary,
                            modifier = Modifier.heightIn(min = CinematicTokens.ControlTouchTarget),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepIndicatorRow(
    currentStep: Int,
    totalSteps: Int,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val progressLabel = stringResource(R.string.intro_progress, currentStep + 1)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = progressLabel,
            color = colors.accentText,
            style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
        )
        Row(
            modifier = Modifier.semantics { contentDescription = progressLabel },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(totalSteps) { index ->
                val isActive = index == currentStep
                val dotWidth by animateDpAsState(
                    targetValue = if (isActive) 24.dp else 8.dp,
                    animationSpec = if (motionEnabled) {
                        tween(
                            durationMillis = CinematicTokens.DurationSelectionMs,
                        )
                    } else {
                        snap()
                    },
                    label = "stepDotWidth",
                )
                val dotColor by animateColorAsState(
                    targetValue = if (isActive) colors.accent else colors.divider,
                    animationSpec = if (motionEnabled) {
                        tween(
                            durationMillis = CinematicTokens.DurationSelectionMs,
                        )
                    } else {
                        snap()
                    },
                    label = "stepDotColor",
                )
                Box(
                    modifier = Modifier
                        .size(width = dotWidth, height = 8.dp)
                        .clip(shapes.pill)
                        .background(dotColor),
                )
            }
        }
    }
}

@Composable
private fun IntroStepContent() {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes

    Surface(
        modifier = Modifier.size(84.dp),
        shape = shapes.large,
        color = colors.accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
        shadowElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.yakusoku_home_mark),
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(44.dp),
            )
        }
    }
    Spacer(Modifier.height(28.dp))
    Text(
        text = stringResource(R.string.intro_welcome),
        color = CinematicTokens.TextPrimary,
        style = CinematicTokens.ScreenHeadingStyle.copy(fontSize = 30.sp, lineHeight = 36.sp),
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.intro_summary),
        color = CinematicTokens.TextSecondary,
        style = CinematicTokens.BodyLargeStyle.copy(lineHeight = 24.sp),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ProfileNameStepContent(
    value: String,
    readOnly: Boolean,
    onValueChange: (String) -> Unit,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes

    Text(
        text = stringResource(R.string.intro_name_title),
        color = CinematicTokens.TextPrimary,
        style = CinematicTokens.ScreenHeadingStyle,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.intro_name_body),
        color = CinematicTokens.TextSecondary,
        style = CinematicTokens.BodyLargeStyle,
    )
    Spacer(Modifier.height(24.dp))
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = readOnly,
        singleLine = true,
        label = { Text(stringResource(R.string.intro_profile_name_label)) },
        placeholder = { Text(LocalProfilePreferences.DEFAULT_PROFILE_NAME) },
        supportingText = {
            Text(
                text = stringResource(R.string.intro_name_helper),
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
            )
        },
        shape = shapes.medium,
        colors = cinematicOutlinedTextFieldColors(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    if (!readOnly && value.isNotEmpty() && !isValidOnboardingProfileName(value)) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Enter a non-blank profile name to continue.",
            style = CinematicTokens.BodySmallStyle,
            color = colors.accentText,
        )
    }
}

@Composable
private fun ExtensionsStepContent() {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes

    Surface(
        modifier = Modifier.size(60.dp),
        shape = shapes.medium,
        color = colors.accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
        shadowElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.Extension,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(28.dp),
            )
        }
    }
    Spacer(Modifier.height(20.dp))
    Text(
        text = stringResource(R.string.intro_extensions_title),
        color = CinematicTokens.TextPrimary,
        style = CinematicTokens.ScreenHeadingStyle,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.intro_extensions_body),
        color = CinematicTokens.TextSecondary,
        style = CinematicTokens.BodyLargeStyle.copy(lineHeight = 24.sp),
    )
}

@Composable
private fun LocalProfileStepContent() {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes

    Text(
        text = stringResource(R.string.intro_local_title),
        color = CinematicTokens.TextPrimary,
        style = CinematicTokens.ScreenHeadingStyle,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.intro_local_body),
        color = CinematicTokens.TextSecondary,
        style = CinematicTokens.BodyLargeStyle,
    )
    Spacer(Modifier.height(20.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.groupedSurface,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LocalInfoRow(
                icon = Icons.Outlined.Shield,
                title = "Strictly on-device",
                body = stringResource(R.string.intro_local_point_private),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.divider),
            )
            LocalInfoRow(
                icon = Icons.Outlined.Lock,
                title = "Encrypted profile transfer",
                body = stringResource(R.string.intro_local_point_transfer),
            )
        }
    }
}

@Composable
private fun LocalInfoRow(
    icon: ImageVector,
    title: String,
    body: String,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = CinematicTokens.BodyLargeStyle.copy(fontWeight = FontWeight.SemiBold),
                color = CinematicTokens.TextPrimary,
            )
            Text(
                text = body,
                style = CinematicTokens.BodySmallStyle.copy(lineHeight = 20.sp),
                color = CinematicTokens.TextSecondary,
            )
        }
    }
}
