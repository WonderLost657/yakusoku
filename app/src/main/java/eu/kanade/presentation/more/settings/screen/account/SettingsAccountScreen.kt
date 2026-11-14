package eu.kanade.presentation.more.settings.screen.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.auth.AuthClient
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SettingsAccountScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val handleBack = LocalBackPress.current
        val authManager = remember { Injekt.get<AuthManager>() }
        val authPreferences = remember { Injekt.get<AuthPreferences>() }
        val authClient = remember { Injekt.get<AuthClient>() }
        val authState by authManager.state.collectAsState()
        val scope = rememberCoroutineScope()

        var showLogoutDialog by remember { mutableStateOf(false) }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = "Account",
                    navigateUp = if (handleBack != null) ({ handleBack() }) else ({ navigator.pop() }),
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            ScrollbarLazyColumn(
                modifier = Modifier
                    .padding(contentPadding)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (val state = authState) {
                    is AuthState.Loading -> {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Processing authentication request...",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }

                    is AuthState.RestoringSession -> {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Restoring session with authentication server...",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }

                    is AuthState.Guest -> {
                        item {
                            GuestStatusCard(
                                onSignInClick = { navigator.push(AuthScreen(isRegisterMode = false)) },
                                onRegisterClick = { navigator.push(AuthScreen(isRegisterMode = true)) },
                            )
                        }
                    }

                    is AuthState.Authenticated -> {
                        item {
                            AuthenticatedUserCard(
                                user = state.user,
                                tokens = state.tokens,
                                onRefreshClick = {
                                    scope.launch { authManager.refreshToken() }
                                },
                                onLogoutClick = { showLogoutDialog = true },
                            )
                        }
                    }

                    is AuthState.BackendUnavailable -> {
                        item {
                            BackendUnavailableUserCard(
                                user = state.user ?: authPreferences.currentUser(),
                                message = state.message,
                                onRetryClick = {
                                    scope.launch { authManager.refreshToken() }
                                },
                                onLogoutClick = { showLogoutDialog = true },
                            )
                        }
                    }

                    is AuthState.EmailVerificationPending -> {
                        item {
                            GuestStatusCard(
                                onSignInClick = { navigator.push(AuthScreen(isRegisterMode = false)) },
                                onRegisterClick = { navigator.push(AuthScreen(isRegisterMode = true)) },
                            )
                        }
                    }

                    is AuthState.Error -> {
                        item {
                            ErrorCard(
                                message = state.message,
                                onDismiss = { authManager.dismissError() },
                            )
                        }
                        item {
                            GuestStatusCard(
                                onSignInClick = { navigator.push(AuthScreen(isRegisterMode = false)) },
                                onRegisterClick = { navigator.push(AuthScreen(isRegisterMode = true)) },
                            )
                        }
                    }
                }

                item {
                    AuthBackendInfoCard(
                        authPreferences = authPreferences,
                        authClient = authClient,
                    )
                }
            }
        }

        if (showLogoutDialog) {
            AlertDialog(
                onDismissRequest = { showLogoutDialog = false },
                title = { Text(text = "Log out of account?") },
                text = {
                    Text(
                        text = "Your local anime library, categories, watch history, and AniList IDs will remain completely safe on this device.",
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showLogoutDialog = false
                            scope.launch {
                                authManager.logout()
                                navigator.replaceAll(AuthScreen(initialMode = AuthMode.WELCOME))
                            }
                        },
                    ) {
                        Text(text = stringResource(MR.strings.logout))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLogoutDialog = false }) {
                        Text(text = "Cancel")
                    }
                },
            )
        }
    }
}

@Composable
private fun GuestStatusCard(
    onSignInClick: () -> Unit,
    onRegisterClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Column {
                    Text(
                        text = "Guest Mode",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "No account connected",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = "Explore anime and keep your library and watch history on this device. Sign in to synchronize supported account preferences.",
                style = MaterialTheme.typography.bodyMedium,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onSignInClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(MR.strings.login))
                }
                OutlinedButton(
                    onClick = onRegisterClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = "Register")
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedUserCard(
    user: eu.kanade.domain.auth.model.AuthUser,
    tokens: eu.kanade.domain.auth.model.AuthTokens,
    onRefreshClick: () -> Unit,
    onLogoutClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PersonOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp),
                )
                Column {
                    Text(
                        text = user.username,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = user.email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Session Active",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            if (tokens.expiresAt > 0L) {
                val formattedExpiry = remember(tokens.expiresAt) {
                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(tokens.expiresAt))
                }
                Text(
                    text = "Access token expires: $formattedExpiry",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onRefreshClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(text = "Refresh")
                }
                Button(
                    onClick = onLogoutClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(text = stringResource(MR.strings.logout))
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Authentication Error",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            TextButton(onClick = onDismiss) {
                Text(text = "Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@Composable
private fun BackendUnavailableUserCard(
    user: eu.kanade.domain.auth.model.AuthUser?,
    message: String,
    onRetryClick: () -> Unit,
    onLogoutClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PersonOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp),
                )
                Column {
                    Text(
                        text = user?.username ?: "Offline User",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (user?.email != null) {
                        Text(
                            text = user.email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Backend Server Unreachable",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Text(
                text = "Session credentials preserved in Android Keystore. Your local library and data remain fully active offline. ${if (message.isNotBlank()) "($message)" else ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onRetryClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(text = "Retry")
                }
                OutlinedButton(
                    onClick = onLogoutClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(text = stringResource(MR.strings.logout))
                }
            }
        }
    }
}

@Composable
private fun AuthBackendInfoCard(
    authPreferences: AuthPreferences,
    authClient: AuthClient,
) {
    var host by remember { mutableStateOf(authPreferences.authApiHost().get()) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editHostInput by remember { mutableStateOf("") }
    var healthStatus by remember { mutableStateOf<String?>(null) }
    var isCheckingHealth by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Authentication Backend",
                    style = MaterialTheme.typography.labelLarge,
                )
                TextButton(
                    onClick = {
                        editHostInput = host
                        showEditDialog = true
                    },
                ) {
                    Icon(imageVector = Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(text = "Change Host", style = MaterialTheme.typography.labelMedium)
                }
            }

            Text(
                text = "Host: $host",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            if (healthStatus != null) {
                Text(
                    text = "Health: $healthStatus",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (healthStatus?.contains("Healthy") ==
                        true
                    ) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isCheckingHealth = true
                            healthStatus = "Testing connection..."
                            val result = authClient.checkHealth()
                            healthStatus = if (result.getOrDefault(false)) {
                                "Healthy (HTTP 200 OK)"
                            } else {
                                "Unreachable (Check Wi-Fi / Server)"
                            }
                            isCheckingHealth = false
                        }
                    },
                    enabled = !isCheckingHealth,
                    modifier = Modifier.weight(1f),
                ) {
                    if (isCheckingHealth) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.size(6.dp))
                    }
                    Text(text = "Test Health")
                }
            }

            Text(
                text = "Protocol: OAuth2 / Bearer JWT token lifecycle with Android Keystore AES-256-GCM encryption.\nArchitecture: Android -> FastAPI Backend -> Supabase PostgreSQL (Managed DB). Android never connects directly to database.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(text = "Configure Auth Service Host") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter the FastAPI server URL (e.g. http://192.168.29.165:8000 for LAN testing or https://api.yakusoku.app for production):",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = editHostInput,
                        onValueChange = { editHostInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Base URL") },
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = editHostInput.trim().trimEnd('/')
                        if (trimmed.isNotBlank()) {
                            authPreferences.authApiHost().set(trimmed)
                            host = trimmed
                            healthStatus = null
                        }
                        showEditDialog = false
                    },
                ) {
                    Text(text = "Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            authPreferences.resetAuthApiHost()
                            host = authPreferences.authApiHost().get()
                            healthStatus = null
                            showEditDialog = false
                        },
                    ) {
                        Text(text = "Reset Default")
                    }
                    TextButton(onClick = { showEditDialog = false }) {
                        Text(text = "Cancel")
                    }
                }
            },
        )
    }
}
