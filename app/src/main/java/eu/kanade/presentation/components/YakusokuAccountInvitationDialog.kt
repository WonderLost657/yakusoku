package eu.kanade.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.runtime.Composable
import eu.kanade.presentation.theme.KineticDialog

@Composable
fun YakusokuAccountInvitationDialog(
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
) {
    KineticDialog(
        onDismissRequest = onDismiss,
        title = "Take your anime journey anywhere",
        icon = Icons.Outlined.AccountCircle,
        message = "Create a Yakusoku account to keep your anime library and preferences connected across devices. Access your personalized experience wherever you sign in.",
        confirmText = "Sign in",
        onConfirm = onSignIn,
        dismissText = "Not now",
    )
}
