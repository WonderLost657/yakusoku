package eu.kanade.presentation.more.settings.screen.account

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.KineticDialogSurface
import eu.kanade.presentation.theme.cinematicCardAction
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.auth.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object SettingsAccountScreen : Screen() {
    @Composable override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val back = LocalBackPress.current
        val manager = remember { Injekt.get<AuthManager>() }
        val state by manager.state.collectAsState()
        val syncPreferences = remember { Injekt.get<eu.kanade.domain.sync.SyncPreferences>() }
        val syncEnabled = remember(syncPreferences) { syncPreferences.isSyncEnabled() }
        val syncStatus = remember(syncPreferences) { syncPreferences.lastSyncStatus() }
        val syncTime = remember(syncPreferences) { syncPreferences.lastSyncTimestamp() }
        val enabled by syncEnabled.changes().collectAsState(syncEnabled.get())
        val status by syncStatus.changes().collectAsState(syncStatus.get())
        val timestamp by syncTime.changes().collectAsState(syncTime.get())
        val syncSummary = when {
            !enabled -> "Paused"
            status == "SYNCING" -> "Syncing"
            status == "ERROR" -> "Last sync failed"
            status == "SUCCESS" && timestamp > 0 -> java.text.DateFormat.getDateTimeInstance().format(java.util.Date(timestamp))
            else -> "No recent sync"
        }
        val scope = rememberCoroutineScope()
        var error by remember(state::class) { mutableStateOf<String?>(null) }
        val id = (state as? AuthState.Authenticated)?.user?.id ?: (state as? AuthState.FirebaseAuthenticated)?.user?.id
        LaunchedEffect(id) {
            if (id != null && state !is AuthState.FirebaseAuthenticated) manager.getCurrentUser().onSuccess { error = null }.onFailure { error = accountError(it) }
        }
        Scaffold(topBar = { behavior -> AppBar(title = "Account and sync", navigateUp = back ?: { navigator.pop(); Unit }, scrollBehavior = behavior) }) { padding ->
            key(id, state::class) {
                when (val account = state) {
                    is AuthState.Authenticated -> AccountEditor(account.user, manager, padding, error, syncSummary = syncSummary) { scope.launch { manager.logout() } }
                    is AuthState.FirebaseAuthenticated -> AccountEditor(account.user, manager, padding, error, syncSummary = syncSummary) { scope.launch { manager.logout() } }
                    AuthState.Loading, AuthState.RestoringSession -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is AuthState.BackendUnavailable -> LazyColumn(contentPadding = padding) {
                        item { Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProfileHeading(account.user, null, "Account offline")
                            Text("Reconnect to edit your profile.")
                            Button(onClick = { scope.launch { manager.getCurrentUser() } }) { Text("Retry") }
                            TextButton(onClick = { scope.launch { manager.logout() } }) { Text("Sign out") }
                        } }
                    }
                    else -> GuestAccountPanel(
                        signIn = { navigator.push(FirebaseEmailAuthScreen(initialMode = FirebaseEmailAuthMode.SIGN_IN)) },
                        register = { navigator.push(FirebaseEmailAuthScreen(initialMode = FirebaseEmailAuthMode.SIGN_UP)) },
                        padding = padding,
                        message = (account as? AuthState.EmailVerificationPending)?.message
                            ?: (account as? AuthState.Error)?.message
                            ?: "Preferences stay on this device until you sign in.",
                    )
                }
            }
        }
    }
}

internal fun accountError(error: Throwable): String = when (error) {
    is AuthException, is IllegalArgumentException -> error.message ?: "Could not save this change."
    else -> "Account service unavailable. Please try again."
}

@Composable
internal fun GuestAccountPanel(
    signIn: () -> Unit,
    register: () -> Unit,
    googleSignIn: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(),
    title: String = "Sign in",
    message: String = "Create or sign in to a Yakusoku account to keep your preferences connected.",
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember { runCatching { Injekt.get<AuthManager>() }.getOrNull() }

    var isGoogleLoading by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ProfileHeading(null, null, title)
                Text(message, style = MaterialTheme.typography.bodyMedium)

                Button(
                    onClick = {
                        if (isGoogleLoading) return@Button
                        if (googleSignIn != null) {
                            googleSignIn()
                        } else if (manager != null) {
                            isGoogleLoading = true
                            scope.launch {
                                val result = manager.signInWithGoogle(context)
                                isGoogleLoading = false
                                result.onFailure { e ->
                                    if (e !is AuthException || e.errorType != AuthErrorType.CANCELLED) {
                                        context.toast(e.message ?: "Google sign-in failed")
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isGoogleLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    if (isGoogleLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text("Sign in with Google")
                    }
                }

                OutlinedButton(
                    onClick = signIn,
                    enabled = !isGoogleLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Sign in with email")
                }

                TextButton(
                    onClick = register,
                    enabled = !isGoogleLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Create account", color = CinematicTokens.AccentGold)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "You can browse and stream without signing in.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun ProfileHeading(user: AuthUser?, avatar: Bitmap?, fallback: String = "Guest", onEditAvatar: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = if (onEditAvatar != null) Modifier.cinematicCardAction("Edit profile picture", onEditAvatar) else Modifier) {
            AccountAvatar(user, avatar, 88.dp)
            if (onEditAvatar != null) Surface(shape = CircleShape, color = CinematicTokens.CoralContainer, modifier = Modifier.align(Alignment.BottomEnd).size(28.dp)) {
                Icon(Icons.Outlined.Edit, null, Modifier.padding(6.dp), tint = CinematicTokens.OnPrimaryCoral)
            }
        }
        Text(user?.displayName?.takeIf { it.isNotBlank() } ?: user?.username ?: fallback,
            style = MaterialTheme.typography.titleLarge, color = CinematicTokens.TextPrimary)
        if (user != null) Text("@${user.username}", style = MaterialTheme.typography.bodyMedium, color = CinematicTokens.AccentGold)
        user?.email?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = CinematicTokens.TextSecondary) }
    }
}

@Composable
internal fun AccountEditor(
    user: AuthUser,
    manager: AuthManager,
    padding: PaddingValues,
    loadError: String?,
    syncSummary: String? = null,
    logout: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Bitmap?>(null) }
    val avatar = rememberAccountAvatar(user, manager)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try { selected = prepareAvatar(context, uri) } catch (e: CancellationException) { throw e } catch (e: Exception) { message = accountError(e) }
            finally { busy = false }
        }
    }
    fun perform(success: String, action: suspend () -> Result<*>) {
        if (busy) return
        busy = true; message = null
        scope.launch {
            try {
                val result = action()
                if (result.isSuccess) { message = success; editor = null; selected = null }
                else message = accountError(requireNotNull(result.exceptionOrNull()))
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = accountError(e) }
            finally { busy = false }
        }
    }
    val editAvatar = {
        if (!busy) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProfileHeading(user, avatar, onEditAvatar = editAvatar.takeUnless { busy })
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = CinematicTokens.AccentGold)
            (message ?: loadError)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = CinematicTokens.TextSecondary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        SettingsGroup(Modifier.padding(horizontal = 16.dp)) {
            SettingsActionRow("Edit profile", "Display name and username", Icons.Outlined.Edit, { editor = "profile" }, enabled = !busy)
            SettingsRowDivider()
            AccountField("Display name", user.displayName.orEmpty())
            AccountField("Username", user.username)
            AccountField("Sign-in method", if (user.passwordAuth) "Email" else "Google")
            syncSummary?.let { AccountField("Library sync", it) }
        }
        if (user.avatarUrl != null) {
            TextButton(onClick = { perform("Profile picture removed.") { manager.saveAvatar(user.id, null) } }, enabled = !busy,
                modifier = Modifier.padding(horizontal = 16.dp).heightIn(min = 48.dp)) { Text("Remove profile picture", color = CinematicTokens.TextSecondary) }
        }
        SettingsGroup(Modifier.padding(horizontal = 16.dp)) {
            SettingsActionRow("Change email", user.email, Icons.Outlined.Email, { editor = "email" }, enabled = !busy)
            SettingsRowDivider()
            if (user.passwordAuth) SettingsActionRow("Change password", "Verify your current password to update", Icons.Outlined.Lock, { editor = "password" }, enabled = !busy)
            else Text("Password managed by your sign-in provider.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium, color = CinematicTokens.TextSecondary)
        }
        SettingsGroup(Modifier.padding(horizontal = 16.dp)) {
            SettingsActionRow("Sign out", "Your library stays on this device", Icons.AutoMirrored.Outlined.Logout, { editor = "logout" }, enabled = !busy, destructive = true)
        }
        Spacer(Modifier.height(8.dp))
    }
    when (editor) {
        "profile" -> ProfileEditDialog(user, busy, message, { editor = null; message = null }) { username, name ->
            perform("Profile saved.") { manager.updateProfile(user.id, username, name) }
        }
        "email" -> EmailEditDialog(user.email, busy, message, { editor = null; message = null }) { email ->
            perform("Email change requested. Check the confirmation emails, then reopen Account to refresh.") { manager.changeEmail(user.id, email) }
        }
        "password" -> PasswordEditDialog(busy, message, { editor = null; message = null }) { current, password ->
            perform("Password updated.") { manager.changePassword(user.id, current, password) }
        }
        "logout" -> KineticDialog(
            onDismissRequest = { if (!busy) editor = null },
            title = "Sign out?",
            message = "Your local library and watch progress will remain on this device.",
            confirmText = "Sign out",
            onConfirm = { if (!busy) { busy = true; logout() } },
            dismissText = "Cancel",
            isDestructive = true,
        )
    }
    selected?.let { bitmap ->
        AvatarEditDialog(bitmap, busy, message, { if (!busy) selected = null }) { crop ->
            perform("Profile picture saved.") { manager.saveAvatar(user.id, encodeAvatar(crop)) }
        }
    }
}

@Composable private fun AccountField(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.ifBlank { "Not set" }, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable internal fun ProfileEditDialog(user: AuthUser, busy: Boolean, error: String?, dismiss: () -> Unit, save: (String, String) -> Unit) {
    var username by rememberSaveable(user.id) { mutableStateOf(user.username) }
    var name by rememberSaveable(user.id) { mutableStateOf(user.displayName.orEmpty()) }
    var invalid by remember { mutableStateOf<String?>(null) }
    EditDialog("Edit profile", busy, dismiss, {
        invalid = runCatching { ProfileValidation.names(username.trim(), name.trim()) }.exceptionOrNull()?.message
        if (invalid == null) save(username.trim(), name.trim())
    }, dirty = username != user.username || name != user.displayName.orEmpty()) {
        OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
        OutlinedTextField(name, { name = it }, label = { Text("Display name") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done), isError = invalid != null, supportingText = { Text("Optional · up to 60 characters") })
        Text("Username is unique; display name is optional.", style = MaterialTheme.typography.bodySmall)
        (invalid ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
@Composable private fun EmailEditDialog(original: String, busy: Boolean, error: String?, dismiss: () -> Unit, save: (String) -> Unit) {
    var email by remember { mutableStateOf(original) }
    var invalid by remember { mutableStateOf<String?>(null) }
    EditDialog("Change email", busy, dismiss, {
        invalid = runCatching { ProfileValidation.email(email.trim()) }.exceptionOrNull()?.message
        if (invalid == null) save(email.trim())
    }, dirty = email != original) {
        OutlinedTextField(email, { email = it }, label = { Text("New email") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true)
        Text("Confirm the change using the emails sent by your account provider.")
        (invalid ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
@Composable internal fun PasswordEditDialog(busy: Boolean, error: String?, dismiss: () -> Unit, save: (String, String) -> Unit) {
    var current by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf<String?>(null) }
    EditDialog("Change password", busy, dismiss, {
        invalid = runCatching {
            require(current.isNotEmpty()) { "Enter your current password." }
            ProfileValidation.password(password)
            require(password == confirm) { "Passwords do not match." }
        }.exceptionOrNull()?.message
        if (invalid == null) save(current, password)
    }, dirty = current.isNotEmpty() || password.isNotEmpty() || confirm.isNotEmpty()) {
        PasswordField("Current password", current, { current = it }, busy)
        PasswordField("New password", password, { password = it }, busy)
        PasswordField("Confirm password", confirm, { confirm = it }, busy)
        (invalid ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
@Composable private fun PasswordField(label: String, value: String, change: (String) -> Unit, busy: Boolean) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(value, change, label = { Text(label) }, singleLine = true, enabled = !busy,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = { IconButton(onClick = { visible = !visible }) {
            Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (visible) "Hide password" else "Show password")
        } })
}
@Composable private fun EditDialog(title: String, busy: Boolean, dismiss: () -> Unit, save: () -> Unit,
    dirty: Boolean = false, content: @Composable ColumnScope.() -> Unit,
) {
    var confirmDiscard by remember { mutableStateOf(false) }
    val requestDismiss = { if (!busy) { if (dirty) confirmDiscard = true else dismiss() } }
    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        KineticDialogSurface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                Text(
                    text = title,
                    style = CinematicTokens.HeadlineMediumStyle.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = CinematicTokens.TextPrimary,
                    ),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .imePadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    CinematicTextButton(
                        text = "Cancel",
                        onClick = requestDismiss,
                        enabled = !busy,
                        contentColor = CinematicTokens.TextSecondary,
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    CinematicPrimaryButton(
                        text = if (busy) "Saving…" else "Save",
                        onClick = save,
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
    if (confirmDiscard) KineticDialog(
        onDismissRequest = { confirmDiscard = false },
        title = "Discard changes?",
        message = "Your unsaved changes will be lost.",
        confirmText = "Discard",
        onConfirm = { confirmDiscard = false; dismiss() },
        dismissText = "Keep editing",
        isDestructive = true,
    )
}
@Composable private fun AvatarEditDialog(bitmap: Bitmap, busy: Boolean, error: String?, dismiss: () -> Unit, save: (Bitmap) -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var vertical by remember { mutableFloatStateOf(0.5f) }
    var horizontal by remember { mutableFloatStateOf(0.5f) }
    val crop = remember(bitmap, zoom, vertical, horizontal) { cropAvatar(bitmap, zoom, vertical, horizontal) }
    EditDialog("Profile picture", busy, dismiss, { save(crop) }, dirty = true) {
        Image(crop.asImageBitmap(), "Profile picture preview", Modifier.size(120.dp).clip(CircleShape).align(Alignment.CenterHorizontally))
        Text("Zoom"); Slider(zoom, { zoom = it }, valueRange = 1f..2f, enabled = !busy)
        Text("Vertical position"); Slider(vertical, { vertical = it }, enabled = !busy)
        Text("Horizontal position"); Slider(horizontal, { horizontal = it }, enabled = !busy)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
