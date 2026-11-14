package eu.kanade.presentation.more.settings.screen.account

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.material.icons.filled.PersonOutline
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
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.auth.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object SettingsAccountScreen : Screen() {
    @Composable override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val back = LocalBackPress.current
        val manager = remember { Injekt.get<AuthManager>() }
        val state by manager.state.collectAsState()
        val scope = rememberCoroutineScope()
        var error by remember(state::class) { mutableStateOf<String?>(null) }
        val id = (state as? AuthState.Authenticated)?.user?.id
        LaunchedEffect(id) {
            if (id != null) manager.getCurrentUser().onSuccess { error = null }.onFailure { error = accountError(it) }
        }
        Scaffold(topBar = { behavior -> AppBar(title = "Account", navigateUp = back ?: { navigator.pop(); Unit }, scrollBehavior = behavior) }) { padding ->
            key(id, state::class) {
                when (val account = state) {
                    is AuthState.Authenticated -> AccountEditor(account.user, manager, padding, error) { scope.launch { manager.logout() } }
                    AuthState.Loading, AuthState.RestoringSession -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is AuthState.BackendUnavailable -> LazyColumn(contentPadding = padding) {
                        item { Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProfileHeading(account.user, null, "Account offline")
                            Text("Reconnect to edit your profile.")
                            Button(onClick = { scope.launch { manager.getCurrentUser() } }) { Text("Retry") }
                            TextButton(onClick = { scope.launch { manager.logout() } }) { Text("Sign out") }
                        } }
                    }
                    else -> GuestAccountPanel({ navigator.push(AuthScreen(isRegisterMode = false)) },
                        { navigator.push(AuthScreen(isRegisterMode = true)) }, padding,
                        message = (account as? AuthState.EmailVerificationPending)?.message ?: "Preferences stay on this device until you sign in.")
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
internal fun GuestAccountPanel(signIn: () -> Unit, register: () -> Unit, padding: PaddingValues = PaddingValues(),
    title: String = "Guest", message: String = "Preferences stay on this device until you sign in.", primaryLabel: String = "Sign in",
) {
    LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
        item { Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileHeading(null, null, title)
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = signIn) { Text(primaryLabel) }
            TextButton(onClick = register) { Text("Create account") }
        } }
    }
}

@Composable
internal fun ProfileHeading(user: AuthUser?, avatar: Bitmap?, fallback: String = "Guest") {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (avatar != null) Image(avatar.asImageBitmap(), "Profile picture", Modifier.size(72.dp).clip(CircleShape))
        else Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Icon(Icons.Default.PersonOutline, "Profile picture placeholder", Modifier.size(72.dp).padding(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f)) {
            Text(user?.displayName?.takeIf { it.isNotBlank() } ?: user?.username ?: fallback, style = MaterialTheme.typography.titleLarge)
            if (user?.displayName?.isNotBlank() == true) Text("@${user.username}", style = MaterialTheme.typography.bodyMedium)
            user?.email?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
internal fun AccountEditor(user: AuthUser, manager: AuthManager, padding: PaddingValues, loadError: String?, logout: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Bitmap?>(null) }
    var avatar by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(user.id, user.avatarUrl) {
        avatar = null
        if (user.avatarUrl != null) manager.loadAvatar(user.id).onSuccess { bytes ->
            avatar = withContext(Dispatchers.Default) { decodeAvatar(bytes) }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try { selected = prepareAvatar(context, uri) } catch (e: CancellationException) { throw e } catch (e: Exception) { message = accountError(e) }
            finally { busy = false }
        }
    }
    fun perform(success: String, action: suspend () -> Result<*>) {
        if (busy) return
        scope.launch {
            busy = true; message = null
            try {
                val result = action()
                if (result.isSuccess) { message = success; editor = null; selected = null }
                else message = accountError(requireNotNull(result.exceptionOrNull()))
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = accountError(e) }
            finally { busy = false }
        }
    }
    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        item { Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProfileHeading(user, avatar)
            TextButton(onClick = { editor = "profile" }, enabled = !busy) { Text("Edit profile") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            (message ?: loadError)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        } }
        item { TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy,
            modifier = Modifier.padding(horizontal = 16.dp)) { Text(if (user.avatarUrl == null) "Add profile picture" else "Replace profile picture") } }
        if (user.avatarUrl != null) item { TextButton(onClick = { perform("Profile picture removed.") { manager.saveAvatar(user.id, null) } }, enabled = !busy,
            modifier = Modifier.padding(horizontal = 16.dp)) { Text("Remove profile picture") } }
        item { AccountField("Username", user.username) }
        item { AccountField("Display name", user.displayName.orEmpty()) }
        item { AccountField("Email", user.email)
            TextButton(onClick = { editor = "email" }, enabled = !busy, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Change email") }
        }
        item {
            if (user.passwordAuth) TextButton(onClick = { editor = "password" }, enabled = !busy, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Change password") }
            else Text("Password managed by your sign-in provider.", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
        item { TextButton(onClick = { editor = "logout" }, modifier = Modifier.padding(16.dp)) { Text("Sign out") } }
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
        "logout" -> AlertDialog(onDismissRequest = { editor = null }, title = { Text("Sign out?") },
            text = { Text("Your local library and watch progress will remain on this device.") },
            confirmButton = { TextButton(onClick = logout) { Text("Sign out") } },
            dismissButton = { TextButton(onClick = { editor = null }) { Text("Cancel") } })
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
    var username by remember { mutableStateOf(user.username) }
    var name by remember { mutableStateOf(user.displayName.orEmpty()) }
    var invalid by remember { mutableStateOf<String?>(null) }
    EditDialog("Edit profile", busy, dismiss, {
        invalid = runCatching { ProfileValidation.names(username.trim(), name.trim()) }.exceptionOrNull()?.message
        if (invalid == null) save(username.trim(), name.trim())
    }) {
        OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, enabled = !busy)
        OutlinedTextField(name, { name = it }, label = { Text("Display name") }, singleLine = true, enabled = !busy)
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
    }) {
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
    }) {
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
@Composable private fun EditDialog(title: String, busy: Boolean, dismiss: () -> Unit, save: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(onDismissRequest = { if (!busy) dismiss() }, title = { Text(title) },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) },
        confirmButton = { TextButton(onClick = save, enabled = !busy) { Text(if (busy) "Saving…" else "Save") } },
        dismissButton = { TextButton(onClick = dismiss, enabled = !busy) { Text("Cancel") } })
}
@Composable private fun AvatarEditDialog(bitmap: Bitmap, busy: Boolean, error: String?, dismiss: () -> Unit, save: (Bitmap) -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var vertical by remember { mutableFloatStateOf(0.5f) }
    var horizontal by remember { mutableFloatStateOf(0.5f) }
    val crop = remember(bitmap, zoom, vertical, horizontal) { cropAvatar(bitmap, zoom, vertical, horizontal) }
    EditDialog("Profile picture", busy, dismiss, { save(crop) }) {
        Image(crop.asImageBitmap(), "Profile picture preview", Modifier.size(120.dp).clip(CircleShape).align(Alignment.CenterHorizontally))
        Text("Zoom"); Slider(zoom, { zoom = it }, valueRange = 1f..2f, enabled = !busy)
        Text("Vertical position"); Slider(vertical, { vertical = it }, enabled = !busy)
        Text("Horizontal position"); Slider(horizontal, { horizontal = it }, enabled = !busy)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
