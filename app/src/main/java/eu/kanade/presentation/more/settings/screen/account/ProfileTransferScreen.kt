package eu.kanade.presentation.more.settings.screen.account

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.theme.CinematicOutlinedButton
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.profile.LocalProfilePreferences
import eu.kanade.tachiyomi.data.profile.ProfileDecryptionException
import eu.kanade.tachiyomi.data.profile.ProfileHeader
import eu.kanade.tachiyomi.data.profile.ProfileTransferManager
import eu.kanade.tachiyomi.data.profile.YakusokuProfileCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.text.DateFormat
import java.time.Instant
import java.util.Date

/**
 * Local-only profile management and AES-256-GCM encrypted `.txt` export/import screen.
 */
class ProfileTransferScreen(
    private val autoStartImport: Boolean = false,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val back = LocalBackPress.current
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }

        val profilePreferences = remember { Injekt.get<LocalProfilePreferences>() }
        val transferManager = remember { Injekt.get<ProfileTransferManager>() }

        val profileNamePref = remember(profilePreferences) { profilePreferences.profileName() }
        val lastExportedPref = remember(profilePreferences) { profilePreferences.lastExportedAt() }
        val rawProfileName by profileNamePref.changes().collectAsState(initial = profileNamePref.get())
        val lastExportedAt by lastExportedPref.changes().collectAsState(initial = lastExportedPref.get())
        val profileName = rawProfileName.trim().ifBlank { LocalProfilePreferences.DEFAULT_PROFILE_NAME }

        var isBusy by remember { mutableStateOf(false) }
        var busyLabel by remember { mutableStateOf("") }

        var showEditNameDialog by remember { mutableStateOf(false) }
        var showExportPassphraseDialog by remember { mutableStateOf(false) }
        var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }

        var pendingImportText by remember { mutableStateOf<String?>(null) }
        var pendingImportHeader by remember { mutableStateOf<ProfileHeader?>(null) }
        var importError by remember { mutableStateOf<String?>(null) }

        val createDocLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/plain"),
        ) { uri: Uri? ->
            val passphrase = pendingExportPassphrase
            pendingExportPassphrase = null
            if (uri == null || passphrase == null) return@rememberLauncherForActivityResult
            isBusy = true
            busyLabel = "Encrypting and saving profile..."
            scope.launch {
                try {
                    val chars = passphrase.toCharArray()
                    val encryptedText = try {
                        transferManager.exportProfile(chars)
                    } finally {
                        chars.fill('\u0000')
                    }
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openOutputStream(uri, "wt")
                            ?: error("Could not open destination file")
                        stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                            writer.write(encryptedText)
                        }
                    }
                    snackbarHostState.showSnackbar("Encrypted profile saved")
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar(
                        e.message?.takeIf { it.isNotBlank() } ?: "Could not export profile file",
                    )
                } finally {
                    isBusy = false
                    busyLabel = ""
                }
            }
        }

        val openDocLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            isBusy = true
            busyLabel = "Reading profile file..."
            scope.launch {
                try {
                    val text = withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openInputStream(uri)
                            ?: error("Could not open selected file")
                        stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    }
                    val header = withContext(Dispatchers.IO) {
                        transferManager.inspectProfile(text)
                    }
                    pendingImportText = text
                    pendingImportHeader = header
                    importError = null
                } catch (_: ProfileDecryptionException) {
                    snackbarHostState.showSnackbar(YakusokuProfileCodec.GENERIC_DECRYPT_ERROR)
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Could not read profile file")
                } finally {
                    isBusy = false
                    busyLabel = ""
                }
            }
        }

        var didAutoLaunch by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(autoStartImport) {
            if (autoStartImport && !didAutoLaunch) {
                didAutoLaunch = true
                openDocLauncher.launch(arrayOf("text/plain", "*/*"))
            }
        }

        val maxWidth = recommendedContentMaxWidth()
        val colors = CinematicTheme.colors
        val shapes = CinematicTheme.shapes

        Scaffold(
            containerColor = colors.canvas,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = { behavior ->
                AppBar(
                    title = "Local Profile",
                    navigateUp = back ?: { if (navigator.canPop) navigator.pop() },
                    scrollBehavior = behavior,
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvas)
                    .padding(padding),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (isBusy) {
                        item(key = "progress") {
                            Surface(
                                shape = shapes.groupedSurface,
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.divider),
                                shadowElevation = 0.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = busyLabel.ifBlank { "Working..." },
                                        style = CinematicTokens.BodyMediumStyle,
                                        color = CinematicTokens.TextPrimary,
                                    )
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = colors.accent,
                                        trackColor = colors.divider,
                                    )
                                }
                            }
                        }
                    }

                    item(key = "profile_name_card") {
                        Surface(
                            shape = shapes.groupedSurface,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.divider),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                LocalProfileAvatar(size = 56.dp)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = profileName,
                                        style = CinematicTokens.AnimeTitleMediumStyle,
                                        color = CinematicTokens.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = formatLastExported(lastExportedAt),
                                        style = CinematicTokens.BodySmallStyle,
                                        color = CinematicTokens.TextSecondary,
                                    )
                                }
                                IconButton(
                                    onClick = { showEditNameDialog = true },
                                    enabled = !isBusy,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit profile name",
                                        tint = colors.accent,
                                    )
                                }
                            }
                        }
                    }

                    item(key = "transfer_actions") {
                        Surface(
                            shape = shapes.groupedSurface,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.divider),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "PORTABLE PROFILE TRANSFER",
                                    style = CinematicTokens.OverlineStyle,
                                    color = colors.accent,
                                )
                                Text(
                                    text =
                                    "Move your anime and manga library, progress, trackers, history, taste " +
                                        "profile, and appearance preferences between devices with one encrypted " +
                                        ".txt file.",
                                    style = CinematicTokens.BodySmallStyle,
                                    color = CinematicTokens.TextSecondary,
                                )
                                CinematicPrimaryButton(
                                    text = "Export Encrypted Profile (.txt)",
                                    onClick = { showExportPassphraseDialog = true },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    icon = Icons.Outlined.FileUpload,
                                )
                                CinematicOutlinedButton(
                                    text = "Import Encrypted Profile (.txt)",
                                    onClick = { openDocLauncher.launch(arrayOf("text/plain", "*/*")) },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    icon = Icons.Outlined.FileDownload,
                                )
                            }
                        }
                    }

                    item(key = "privacy_assurance") {
                        Surface(
                            shape = shapes.groupedSurface,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.divider),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "100% local · No cloud account · AES-256-GCM encrypted",
                                        style = CinematicTokens.BodyLargeStyle.copy(fontWeight = FontWeight.Medium),
                                        color = CinematicTokens.TextPrimary,
                                    )
                                    Text(
                                        text =
                                        "Your profile never leaves your device unless you export it. Exported " +
                                            "files are Gzip-compressed and encrypted with AES-256-GCM using " +
                                            "PBKDF2-SHA256 (310,000 iterations) with metadata tampering " +
                                            "protection.",
                                        style = CinematicTokens.BodySmallStyle,
                                        color = CinematicTokens.TextSecondary,
                                    )
                                }
                            }
                        }
                    }

                    item(key = "spacer") { Spacer(Modifier.height(12.dp)) }
                }
            }
        }

        if (showEditNameDialog) {
            EditProfileNameDialog(
                initialName = profileName,
                onDismiss = { showEditNameDialog = false },
                onSave = { updated ->
                    profilePreferences.setProfileName(updated)
                    showEditNameDialog = false
                },
            )
        }

        if (showExportPassphraseDialog) {
            ExportPassphraseDialog(
                onDismiss = { showExportPassphraseDialog = false },
                onConfirm = { passphrase ->
                    showExportPassphraseDialog = false
                    pendingExportPassphrase = passphrase
                    createDocLauncher.launch(YakusokuProfileCodec.defaultFilename(profileName))
                },
            )
        }

        val header = pendingImportHeader
        val encodedText = pendingImportText
        if (header != null && encodedText != null) {
            ImportPassphraseDialog(
                header = header,
                errorMessage = importError,
                isBusy = isBusy,
                onDismiss = {
                    if (!isBusy) {
                        pendingImportHeader = null
                        pendingImportText = null
                        importError = null
                    }
                },
                onConfirm = { passphrase ->
                    isBusy = true
                    busyLabel = "Decrypting and restoring profile..."
                    importError = null
                    scope.launch {
                        val chars = passphrase.toCharArray()
                        try {
                            val summary = transferManager.importProfile(encodedText, chars)
                            pendingImportHeader = null
                            pendingImportText = null
                            importError = null
                            snackbarHostState.showSnackbar(summary.formatMessage())
                        } catch (_: ProfileDecryptionException) {
                            importError = YakusokuProfileCodec.GENERIC_DECRYPT_ERROR
                        } catch (e: Exception) {
                            importError = e.message?.takeIf { it.isNotBlank() }
                                ?: YakusokuProfileCodec.GENERIC_DECRYPT_ERROR
                        } finally {
                            chars.fill('\u0000')
                            isBusy = false
                            busyLabel = ""
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun EditProfileNameDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CinematicTheme.colors.surface,
        title = {
            Text(
                text = "Edit profile name",
                color = CinematicTokens.TextPrimary,
            )
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= LocalProfilePreferences.MAX_PROFILE_NAME_LENGTH) draft = it },
                singleLine = true,
                label = { Text("Profile name") },
                placeholder = { Text(LocalProfilePreferences.DEFAULT_PROFILE_NAME) },
                colors = cinematicOutlinedTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            CinematicPrimaryButton(
                text = "Save",
                onClick = { onSave(draft) },
            )
        },
        dismissButton = {
            CinematicTextButton(
                text = "Cancel",
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun ExportPassphraseDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    val tooShort = passphrase.isNotEmpty() && passphrase.length < YakusokuProfileCodec.MIN_PASSPHRASE_LENGTH
    val mismatch = confirm.isNotEmpty() && passphrase != confirm
    val canConfirm = passphrase.length >= YakusokuProfileCodec.MIN_PASSPHRASE_LENGTH && passphrase == confirm

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CinematicTheme.colors.surface,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = CinematicTheme.colors.accent,
            )
        },
        title = {
            Text(
                text = "Encrypt profile export",
                color = CinematicTokens.TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text =
                    "Choose a passphrase (at least ${YakusokuProfileCodec.MIN_PASSPHRASE_LENGTH} characters). " +
                        "Yakusoku cannot recover forgotten passphrases.",
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    singleLine = true,
                    label = { Text("Passphrase") },
                    isError = tooShort,
                    supportingText = if (tooShort) {
                        { Text("Minimum ${YakusokuProfileCodec.MIN_PASSPHRASE_LENGTH} characters") }
                    } else {
                        null
                    },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (visible) "Hide passphrase" else "Show passphrase",
                            )
                        }
                    },
                    colors = cinematicOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    singleLine = true,
                    label = { Text("Confirm passphrase") },
                    isError = mismatch,
                    supportingText = if (mismatch) {
                        { Text("Passphrases do not match") }
                    } else {
                        null
                    },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    colors = cinematicOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            CinematicPrimaryButton(
                text = "Choose file location",
                onClick = { onConfirm(passphrase) },
                enabled = canConfirm,
            )
        },
        dismissButton = {
            CinematicTextButton(
                text = "Cancel",
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun ImportPassphraseDialog(
    header: ProfileHeader,
    errorMessage: String?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val dateLabel = remember(header.exportedAt) { formatIsoTimestamp(header.exportedAt) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CinematicTheme.colors.surface,
        icon = {
            Icon(
                imageVector = Icons.Outlined.FileDownload,
                contentDescription = null,
                tint = CinematicTheme.colors.accent,
            )
        },
        title = {
            Text(
                text = "Import encrypted profile",
                color = CinematicTokens.TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Import profile for ${header.profileName} (exported $dateLabel)?",
                    style = CinematicTokens.BodyMediumStyle,
                    color = CinematicTokens.TextPrimary,
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    singleLine = true,
                    enabled = !isBusy,
                    label = { Text("Passphrase") },
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg -> { Text(msg) } },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (visible) "Hide passphrase" else "Show passphrase",
                            )
                        }
                    },
                    colors = cinematicOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            CinematicPrimaryButton(
                text = "Decrypt & restore",
                onClick = { onConfirm(passphrase) },
                enabled = !isBusy && passphrase.isNotEmpty(),
            )
        },
        dismissButton = {
            CinematicTextButton(
                text = "Cancel",
                onClick = onDismiss,
                enabled = !isBusy,
            )
        },
    )
}

private fun formatLastExported(epochMillis: Long): String {
    if (epochMillis <= 0L) return "Not exported yet · 100% local"
    val formatted = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMillis))
    return "Last exported $formatted"
}

private fun formatIsoTimestamp(iso: String): String {
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return iso
    return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date.from(instant))
}
