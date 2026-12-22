package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.playback.PlaybackManager
import eu.kanade.tachiyomi.data.playback.PlaybackPreferences
import eu.kanade.tachiyomi.data.playback.jellyfin.JellyfinApiClient
import eu.kanade.tachiyomi.data.playback.jellyfin.JellyfinTokenStorage
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object PlayerSettingsPlaybackScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val handleBack = LocalBackPress.current
        val playbackPreferences = remember { Injekt.get<PlaybackPreferences>() }
        val tokenStorage = remember { Injekt.get<JellyfinTokenStorage>() }
        val apiClient = remember { Injekt.get<JellyfinApiClient>() }
        val scope = rememberCoroutineScope()

        val activeProvider by playbackPreferences.activePlaybackProvider().collectAsState()
        val directStreamPref = playbackPreferences.jellyfinDirectStream()
        val directStream by directStreamPref.collectAsState()

        var serverUrlInput by remember { mutableStateOf(playbackPreferences.jellyfinServerUrl().get()) }
        var usernameInput by remember { mutableStateOf(playbackPreferences.jellyfinUsername().get()) }
        var passwordInput by remember { mutableStateOf("") }

        var isLoggingIn by remember { mutableStateOf(false) }
        var isTestingConnection by remember { mutableStateOf(false) }
        var testResult by remember { mutableStateOf<String?>(null) }
        var isTestSuccess by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        val currentToken = tokenStorage.getToken()
        val currentUserId = playbackPreferences.jellyfinUserId().get()
        val isJellyfinConfigured = !currentToken.isNullOrBlank() && currentUserId.isNotBlank()

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = "Playback Providers",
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
                // Provider Selection Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Active Playback Provider",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Choose which engine resolves streams when you watch an episode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = activeProvider == PlaybackManager.PROVIDER_DEFAULT,
                                    onClick = {
                                        playbackPreferences.activePlaybackProvider()
                                            .set(PlaybackManager.PROVIDER_DEFAULT)
                                    },
                                )
                                Column(modifier = Modifier.padding(start = 8.dp)) {
                                    Text(
                                        text = "Default / Built-in Source",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = "Uses catalog source extractors directly",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = activeProvider == PlaybackManager.PROVIDER_JELLYFIN,
                                    onClick = {
                                        playbackPreferences.activePlaybackProvider()
                                            .set(PlaybackManager.PROVIDER_JELLYFIN)
                                    },
                                )
                                Column(modifier = Modifier.padding(start = 8.dp)) {
                                    Text(text = "Jellyfin Media Server", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "Stream high-bitrate media directly from your home library",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // Jellyfin Configuration Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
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
                                    imageVector = Icons.Outlined.Dns,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Jellyfin Server Configuration",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }

                            if (errorMessage != null) {
                                Card(
                                    shape = RoundedCornerShape(8.dp),
                                    colors =
                                    CardDefaults.cardColors(
                                        containerColor =
                                        MaterialTheme.colorScheme.errorContainer,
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
                                            text = errorMessage.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = { errorMessage = null }) {
                                            Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
                                        }
                                    }
                                }
                            }

                            if (testResult != null) {
                                Card(
                                    shape = RoundedCornerShape(8.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor =
                                        if (isTestSuccess) {
                                            MaterialTheme.colorScheme
                                                .primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.errorContainer
                                        },
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector =
                                            if (isTestSuccess) {
                                                Icons.Outlined.CheckCircle
                                            } else {
                                                Icons.Outlined
                                                    .ErrorOutline
                                            },
                                            contentDescription = null,
                                            tint =
                                            if (isTestSuccess) {
                                                MaterialTheme.colorScheme
                                                    .onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            },
                                        )
                                        Text(
                                            text = testResult.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color =
                                            if (isTestSuccess) {
                                                MaterialTheme.colorScheme
                                                    .onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = { testResult = null }) {
                                            Text("Dismiss")
                                        }
                                    }
                                }
                            }

                            if (isJellyfinConfigured) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Connected as ${playbackPreferences.jellyfinUsername().get()}",
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(
                                            text = playbackPreferences.jellyfinServerUrl().get(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                isTestingConnection = true
                                                testResult = null
                                                val server = playbackPreferences.jellyfinServerUrl().get()
                                                val tok = tokenStorage.getToken()
                                                val result = apiClient.testConnection(server, tok)
                                                result.fold(
                                                    onSuccess = { info ->
                                                        isTestSuccess = true
                                                        testResult =
                                                            "Connected to ${info.serverName} (v${info.version})"
                                                    },
                                                    onFailure = { err ->
                                                        isTestSuccess = false
                                                        testResult = "Connection failed: ${err.message}"
                                                    },
                                                )
                                                isTestingConnection = false
                                            }
                                        },
                                        enabled = !isTestingConnection,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        if (isTestingConnection) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                            )
                                            Spacer(modifier = Modifier.size(8.dp))
                                        }
                                        Text("Test Connection")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            tokenStorage.clearToken()
                                            playbackPreferences.jellyfinUserId().set("")
                                            testResult = null
                                            errorMessage = null
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Disconnect")
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = serverUrlInput,
                                    onValueChange = { serverUrlInput = it },
                                    label = { Text("Server URL (e.g. http://192.168.1.100:8096)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { usernameInput = it },
                                    label = { Text("Username") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                Button(
                                    onClick = {
                                        scope.launch {
                                            isLoggingIn = true
                                            errorMessage = null
                                            testResult = null
                                            val trimmedUrl = serverUrlInput.trim().trimEnd('/')
                                            val trimmedUser = usernameInput.trim()
                                            val result = apiClient.authenticate(trimmedUrl, trimmedUser, passwordInput)
                                            result.fold(
                                                onSuccess = { authResp ->
                                                    playbackPreferences.jellyfinServerUrl().set(trimmedUrl)
                                                    playbackPreferences.jellyfinUsername().set(trimmedUser)
                                                    playbackPreferences.jellyfinUserId().set(authResp.user.id)
                                                    tokenStorage.saveToken(authResp.accessToken)
                                                    passwordInput = ""
                                                    isTestSuccess = true
                                                    testResult = "Logged in successfully as ${authResp.user.name}"
                                                },
                                                onFailure = { err ->
                                                    errorMessage = "Login failed: ${err.message}"
                                                },
                                            )
                                            isLoggingIn = false
                                        }
                                    },
                                    enabled = !isLoggingIn && serverUrlInput.isNotBlank() && usernameInput.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (isLoggingIn) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.size(8.dp))
                                    }
                                    Text("Connect & Authenticate")
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Prefer Direct Stream", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Plays original MKV/MP4 files with native multi-track audio and subtitle " +
                                            "support instead of transcoding",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = directStream,
                                    onCheckedChange = { directStreamPref.set(it) },
                                )
                            }
                        }
                    }
                }

                // Architecture and Safety Information
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Strict Identity Matching Guardrails",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "1. Exact AniDB provider ID matching is verified first.\n" +
                                    "2. Titles are normalized and cross-referenced with production year (diff <= 1 " +
                                    "year) to prevent mismatched remakes or sequels.\n" +
                                    "3. Ambiguous matches are automatically rejected.\n" +
                                    "4. If a video is unavailable on Jellyfin, Yakusoku falls back gracefully to " +
                                    "built-in source streams.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
