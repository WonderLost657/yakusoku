package eu.kanade.presentation.more.settings.screen.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

enum class FirebaseEmailAuthMode {
    SIGN_IN,
    SIGN_UP,
    RECOVER_PASSWORD,
}

data class FirebaseEmailAuthScreen(
    val initialMode: FirebaseEmailAuthMode = FirebaseEmailAuthMode.SIGN_IN,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val back = LocalBackPress.current
        val authManager = remember { Injekt.get<AuthManager>() }
        val authState by authManager.state.collectAsState()
        val scope = rememberCoroutineScope()
        val focusManager = LocalFocusManager.current

        var currentMode by remember { mutableStateOf(initialMode) }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }
        var displayName by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }

        var isLoading by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        var successMessage by remember { mutableStateOf<String?>(null) }

        BackHandler(enabled = true) {
            if (currentMode != FirebaseEmailAuthMode.SIGN_IN) {
                errorMessage = null
                successMessage = null
                currentMode = FirebaseEmailAuthMode.SIGN_IN
            } else {
                if (navigator.canPop) {
                    navigator.pop()
                }
            }
        }

        LaunchedEffect(authState) {
            if (authState is AuthState.Authenticated || authState is AuthState.FirebaseAuthenticated) {
                if (navigator.canPop) {
                    navigator.pop()
                }
            }
        }

        val topTitle = when (currentMode) {
            FirebaseEmailAuthMode.SIGN_IN -> "Sign in with Email"
            FirebaseEmailAuthMode.SIGN_UP -> "Create Firebase Account"
            FirebaseEmailAuthMode.RECOVER_PASSWORD -> "Reset Password"
        }

        Scaffold(
            containerColor = CinematicTokens.Canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = topTitle,
                    navigateUp = back ?: { if (navigator.canPop) navigator.pop(); Unit },
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            val maxWidth = recommendedContentMaxWidth()
            Box(
                modifier = Modifier.fillMaxSize().background(CinematicTokens.Canvas),
                contentAlignment = Alignment.TopCenter,
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (errorMessage != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CinematicTokens.ShapeGroupedSurface,
                        color = CinematicTokens.ErrorContainer,
                        border = BorderStroke(1.dp, CinematicTokens.Error.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = CinematicTokens.Error,
                            )
                            Text(
                                text = errorMessage.orEmpty(),
                                style = CinematicTokens.BodySmallStyle,
                                color = CinematicTokens.Error,
                                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                }

                if (successMessage != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CinematicTokens.ShapeGroupedSurface,
                        color = CinematicTokens.SuccessContainer,
                        border = BorderStroke(1.dp, CinematicTokens.Success.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = CinematicTokens.Success,
                            )
                            Text(
                                text = successMessage.orEmpty(),
                                style = CinematicTokens.BodySmallStyle,
                                color = CinematicTokens.TextPrimary,
                                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                }

                when (currentMode) {
                    FirebaseEmailAuthMode.SIGN_IN -> {
                        Text(
                            text = "Use the email address associated with your Yakusoku account.",
                            style = CinematicTokens.BodyMediumStyle,
                            color = CinematicTokens.TextSecondary,
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                errorMessage = null
                            },
                            label = { Text("Email address") },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = cinematicOutlinedTextFieldColors(),
                            shape = CinematicTokens.ShapeGroupedSurface,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                errorMessage = null
                            },
                            label = { Text("Password") },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = cinematicOutlinedTextFieldColors(),
                            shape = CinematicTokens.ShapeGroupedSurface,
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() },
                            ),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                        tint = CinematicTokens.TextSecondary,
                                    )
                                }
                            },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            CinematicTextButton(
                                text = "Forgot Password?",
                                onClick = {
                                    errorMessage = null
                                    successMessage = null
                                    currentMode = FirebaseEmailAuthMode.RECOVER_PASSWORD
                                },
                                contentColor = CinematicTokens.AccentGoldText,
                            )
                        }

                        CinematicPrimaryButton(
                            text = if (isLoading) "Signing In…" else "Sign In",
                            onClick = {
                                focusManager.clearFocus()
                                if (email.isBlank() || password.isEmpty()) {
                                    errorMessage = "Email address and password are required."
                                    return@CinematicPrimaryButton
                                }
                                isLoading = true
                                errorMessage = null
                                scope.launch {
                                    val result = authManager.signInWithFirebaseEmail(email.trim(), password)
                                    result.onFailure { e ->
                                        errorMessage = e.message ?: "Sign-in failed."
                                    }
                                    isLoading = false
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Don't have an account?", style = CinematicTokens.BodyMediumStyle, color = CinematicTokens.TextSecondary)
                            CinematicTextButton(
                                text = "Create Account",
                                onClick = {
                                    errorMessage = null
                                    successMessage = null
                                    currentMode = FirebaseEmailAuthMode.SIGN_UP
                                },
                                contentColor = CinematicTokens.AccentGoldText,
                            )
                        }
                    }

                    FirebaseEmailAuthMode.SIGN_UP -> {
                        Text(
                            text = "Create a new Firebase account to sync your preferences across devices.",
                            style = CinematicTokens.BodyMediumStyle,
                            color = CinematicTokens.TextSecondary,
                        )

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Display Name (Optional)") },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = cinematicOutlinedTextFieldColors(),
                            shape = CinematicTokens.ShapeGroupedSurface,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                errorMessage = null
                            },
                            label = { Text("Email address") },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = cinematicOutlinedTextFieldColors(),
                            shape = CinematicTokens.ShapeGroupedSurface,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                errorMessage = null
                            },
                            label = { Text("Password") },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = cinematicOutlinedTextFieldColors(),
                            shape = CinematicTokens.ShapeGroupedSurface,
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )

                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                errorMessage = null
                            },
                            label = { Text("Confirm Password") },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = cinematicOutlinedTextFieldColors(),
                            shape = CinematicTokens.ShapeGroupedSurface,
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() },
                            ),
                        )

                        CinematicPrimaryButton(
                            text = if (isLoading) "Creating Account…" else "Create Account",
                            onClick = {
                                focusManager.clearFocus()
                                if (email.isBlank() || password.isEmpty()) {
                                    errorMessage = "Email and password are required."
                                    return@CinematicPrimaryButton
                                }
                                if (password.length < 6) {
                                    errorMessage = "Password must be at least 6 characters."
                                    return@CinematicPrimaryButton
                                }
                                if (password != confirmPassword) {
                                    errorMessage = "Passwords do not match."
                                    return@CinematicPrimaryButton
                                }
                                isLoading = true
                                errorMessage = null
                                scope.launch {
                                    val result = authManager.registerWithFirebaseEmail(email.trim(), password, displayName.takeIf { it.isNotBlank() })
                                    result.onFailure { e ->
                                        errorMessage = e.message ?: "Account creation failed."
                                    }
                                    isLoading = false
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Already have an account?", style = CinematicTokens.BodyMediumStyle, color = CinematicTokens.TextSecondary)
                            CinematicTextButton(
                                text = "Sign In",
                                onClick = {
                                    errorMessage = null
                                    successMessage = null
                                    currentMode = FirebaseEmailAuthMode.SIGN_IN
                                },
                                contentColor = CinematicTokens.AccentGoldText,
                            )
                        }
                    }

                    FirebaseEmailAuthMode.RECOVER_PASSWORD -> {
                        Text(
                            text = "Enter your email address to receive a password reset email.",
                            style = CinematicTokens.BodyMediumStyle,
                            color = CinematicTokens.TextSecondary,
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                errorMessage = null
                                successMessage = null
                            },
                            label = { Text("Email address") },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = cinematicOutlinedTextFieldColors(),
                            shape = CinematicTokens.ShapeGroupedSurface,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() },
                            ),
                        )

                        CinematicPrimaryButton(
                            text = if (isLoading) "Sending…" else "Send Reset Link",
                            onClick = {
                                focusManager.clearFocus()
                                if (email.isBlank()) {
                                    errorMessage = "Please enter your email address."
                                    return@CinematicPrimaryButton
                                }
                                isLoading = true
                                errorMessage = null
                                successMessage = null
                                scope.launch {
                                    val result = authManager.sendFirebasePasswordReset(email.trim())
                                    if (result.isSuccess) {
                                        successMessage = "Password reset email sent. Check your inbox."
                                    } else {
                                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to send reset email."
                                    }
                                    isLoading = false
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CinematicTextButton(
                                text = "Back to Sign In",
                                onClick = {
                                    errorMessage = null
                                    successMessage = null
                                    currentMode = FirebaseEmailAuthMode.SIGN_IN
                                },
                                contentColor = CinematicTokens.AccentGoldText,
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
