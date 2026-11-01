package eu.kanade.presentation.more.settings.screen.account

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.LoginCredentials
import eu.kanade.domain.auth.model.RegisterCredentials
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.home.HomeScreen
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

enum class AuthMode {
    WELCOME,
    LOGIN,
    SIGN_UP,
    RECOVER_PASSWORD,
    EMAIL_VERIFICATION,
}

data class AuthScreen(
    val initialMode: AuthMode = AuthMode.WELCOME,
    val isRegisterMode: Boolean = false,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val authManager = remember { Injekt.get<AuthManager>() }
        val authState by authManager.state.collectAsState()
        val scope = rememberCoroutineScope()
        val focusManager = LocalFocusManager.current

        var currentMode by remember {
            mutableStateOf(
                if (isRegisterMode) AuthMode.SIGN_UP else initialMode,
            )
        }

        var username by remember { mutableStateOf("") }
        var emailOrUsername by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }
        var recoveryEmail by remember { mutableStateOf("") }
        var recoverySent by remember { mutableStateOf(false) }
        var isRecoveryLoading by remember { mutableStateOf(false) }
        var clientValidationError by remember { mutableStateOf<String?>(null) }

        BackHandler(enabled = currentMode != AuthMode.WELCOME) {
            authManager.dismissError()
            clientValidationError = null
            currentMode = AuthMode.WELCOME
        }

        val onContinueGuest: () -> Unit = {
            authManager.selectGuestMode()
            if (navigator.canPop) {
                navigator.pop()
            } else {
                navigator.replaceAll(HomeScreen)
            }
            Unit
        }

        LaunchedEffect(authState) {
            when (authState) {
                is AuthState.Authenticated -> {
                    if (navigator.canPop) {
                        navigator.pop()
                    } else {
                        navigator.replaceAll(HomeScreen)
                    }
                }
                is AuthState.EmailVerificationPending -> {
                    currentMode = AuthMode.EMAIL_VERIFICATION
                }
                else -> Unit
            }
        }

        val isLoading = authState is AuthState.Loading || authState is AuthState.RestoringSession || isRecoveryLoading

        Scaffold(
            topBar = { scrollBehavior ->
                val title = when (currentMode) {
                    AuthMode.WELCOME -> "Yakusoku"
                    AuthMode.LOGIN -> "Sign In"
                    AuthMode.SIGN_UP -> "Create Account"
                    AuthMode.RECOVER_PASSWORD -> "Reset Password"
                    AuthMode.EMAIL_VERIFICATION -> "Email Verification"
                }
                val navUp: (() -> Unit)? = if (currentMode != AuthMode.WELCOME) {
                    {
                        authManager.dismissError()
                        clientValidationError = null
                        currentMode = AuthMode.WELCOME
                    }
                } else if (navigator.canPop) {
                    {
                        navigator.pop()
                        Unit
                    }
                } else {
                    null
                }
                AppBar(
                    title = title,
                    navigateUp = navUp,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        TextButton(onClick = onContinueGuest) {
                            Text(text = "Guest Mode")
                        }
                    },
                )
            },
        ) { contentPadding ->
            ScrollbarLazyColumn(
                modifier = Modifier
                    .padding(contentPadding)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Welcome / Choice Screen
                if (currentMode == AuthMode.WELCOME) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 16.dp)
                                    .clip(RoundedCornerShape(24.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_yakusoku_logo),
                                    contentDescription = "Yakusoku Official Logo",
                                    modifier = Modifier.size(120.dp),
                                )
                            }
                            Text(
                                text = "Yakusoku",
                                style = CinematicTokens.brandHeadingStyle(),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "— 約束 —",
                                style = CinematicTokens.brandJapaneseSubtitleStyle(),
                                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                            )
                            Text(
                                text = "Cinematic Anime Streaming",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Sign in to synchronize your profile and preferences, or continue seamlessly as a guest with full local library features.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                clientValidationError = null
                                authManager.dismissError()
                                currentMode = AuthMode.LOGIN
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            Text(text = "Sign In")
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = {
                                clientValidationError = null
                                authManager.dismissError()
                                currentMode = AuthMode.SIGN_UP
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            Text(text = "Create Account")
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            TextButton(onClick = onContinueGuest) {
                                Text(
                                    text = "Continue as Guest",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Error / Info banners for Auth forms
                if (currentMode != AuthMode.WELCOME) {
                    item {
                        val serverError = (authState as? AuthState.Error)?.message
                        val displayError = clientValidationError ?: serverError

                        AnimatedVisibility(visible = displayError != null) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Text(
                                        text = displayError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                // Login Mode
                if (currentMode == AuthMode.LOGIN) {
                    item {
                        Text(
                            text = "Sign in with your email or username to access your synchronized profile.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = emailOrUsername,
                            onValueChange = {
                                emailOrUsername = it
                                clientValidationError = null
                            },
                            label = { Text("Email or Username") },
                            singleLine = true,
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                clientValidationError = null
                            },
                            label = { Text("Password") },
                            singleLine = true,
                            enabled = !isLoading,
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
                                    )
                                }
                            },
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = {
                                    clientValidationError = null
                                    authManager.dismissError()
                                    recoveryEmail = emailOrUsername.takeIf { it.contains("@") } ?: ""
                                    currentMode = AuthMode.RECOVER_PASSWORD
                                },
                            ) {
                                Text(
                                    text = "Forgot Password?",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                if (emailOrUsername.isBlank() || password.isEmpty()) {
                                    clientValidationError = "Please enter your email/username and password."
                                    return@Button
                                }
                                clientValidationError = null
                                scope.launch {
                                    authManager.login(
                                        LoginCredentials(
                                            emailOrUsername = emailOrUsername.trim(),
                                            password = password,
                                        ),
                                    )
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(text = "Sign In")
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Don't have an account?",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            TextButton(
                                onClick = {
                                    clientValidationError = null
                                    authManager.dismissError()
                                    currentMode = AuthMode.SIGN_UP
                                },
                            ) {
                                Text(text = "Create One")
                            }
                        }
                    }
                }

                // Sign Up Mode
                if (currentMode == AuthMode.SIGN_UP) {
                    item {
                        Text(
                            text = "Create an account to securely access your personal profile across devices.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = username,
                            onValueChange = {
                                username = it
                                clientValidationError = null
                            },
                            label = { Text("Username") },
                            singleLine = true,
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                clientValidationError = null
                            },
                            label = { Text("Email Address") },
                            singleLine = true,
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                clientValidationError = null
                            },
                            label = { Text("Password") },
                            supportingText = {
                                val strength = when {
                                    password.isEmpty() -> ""
                                    password.length < 6 -> "Too short (minimum 6 characters)"
                                    password.length < 10 -> "Moderate password"
                                    else -> "Strong password"
                                }
                                if (strength.isNotEmpty()) {
                                    Text(
                                        text = strength,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (password.length < 6) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                            singleLine = true,
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    )
                                }
                            },
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                clientValidationError = null
                            },
                            label = { Text("Confirm Password") },
                            singleLine = true,
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() },
                            ),
                        )
                    }

                    item {
                        Text(
                            text = "By creating an account, your library data remains safe locally and guest access is always available.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    item {
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                if (username.isBlank() || email.isBlank() || password.isEmpty()) {
                                    clientValidationError = "Please fill in all registration fields."
                                    return@Button
                                }
                                if (!email.contains("@")) {
                                    clientValidationError = "Please enter a valid email address."
                                    return@Button
                                }
                                if (password.length < 6) {
                                    clientValidationError = "Password must be at least 6 characters long."
                                    return@Button
                                }
                                if (password != confirmPassword) {
                                    clientValidationError = "Passwords do not match."
                                    return@Button
                                }
                                clientValidationError = null
                                scope.launch {
                                    authManager.register(
                                        RegisterCredentials(
                                            username = username.trim(),
                                            email = email.trim(),
                                            password = password,
                                        ),
                                    )
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(text = "Create Account")
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Already have an account?",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            TextButton(
                                onClick = {
                                    clientValidationError = null
                                    authManager.dismissError()
                                    currentMode = AuthMode.LOGIN
                                },
                            ) {
                                Text(text = "Sign In")
                            }
                        }
                    }
                }

                // Password Recovery Mode
                if (currentMode == AuthMode.RECOVER_PASSWORD) {
                    item {
                        Text(
                            text = "Enter your registered email address to receive password recovery instructions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (recoverySent) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "A password recovery email has been sent to $recoveryEmail. Please check your inbox and spam folders.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            OutlinedTextField(
                                value = recoveryEmail,
                                onValueChange = {
                                    recoveryEmail = it
                                    clientValidationError = null
                                },
                                label = { Text("Registered Email") },
                                singleLine = true,
                                enabled = !isLoading,
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { focusManager.clearFocus() },
                                ),
                            )
                        }

                        item {
                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    if (recoveryEmail.isBlank() || !recoveryEmail.contains("@")) {
                                        clientValidationError = "Please enter a valid email address."
                                        return@Button
                                    }
                                    clientValidationError = null
                                    scope.launch {
                                        isRecoveryLoading = true
                                        val result = authManager.recoverPassword(recoveryEmail.trim())
                                        isRecoveryLoading = false
                                        if (result.isSuccess) {
                                            recoverySent = true
                                        } else {
                                            clientValidationError = result.exceptionOrNull()?.message ?: "Failed to send reset link."
                                        }
                                    }
                                },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Text(text = "Send Reset Link")
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            TextButton(
                                onClick = {
                                    clientValidationError = null
                                    authManager.dismissError()
                                    currentMode = AuthMode.LOGIN
                                },
                            ) {
                                Text(text = "Return to Sign In")
                            }
                        }
                    }
                }

                // Email Verification Mode
                if (currentMode == AuthMode.EMAIL_VERIFICATION) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Mail,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(48.dp),
                                )
                                Text(
                                    text = "Confirm Your Email",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "A confirmation link was dispatched. Once confirmed in your email client, you can sign in to your Yakusoku account.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                clientValidationError = null
                                authManager.dismissError()
                                currentMode = AuthMode.LOGIN
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            Text(text = "Proceed to Sign In")
                        }
                    }
                }
            }
        }
    }
}
