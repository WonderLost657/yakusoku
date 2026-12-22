package eu.kanade.presentation.more.settings.screen.account

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.rememberContentReplacementMotion
import eu.kanade.tachiyomi.data.auth.decodeAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Private avatar loading stays on the existing authenticated account API. Never fetch on recomposition. */
@Composable
internal fun rememberAccountAvatar(
    user: AuthUser?,
    manager: AuthManager?,
    allowRemoteAvatar: Boolean = true,
): Bitmap? {
    // A fresh state per identity prevents even a frame of another account's image.
    val avatar = remember(user?.id, user?.avatarUrl, manager, allowRemoteAvatar) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(user?.id, user?.avatarUrl, manager, allowRemoteAvatar) {
        if (allowRemoteAvatar && user?.avatarUrl != null && manager != null) {
            manager.loadAvatar(user.id).onSuccess { bytes ->
                avatar.value = withContext(Dispatchers.Default) { decodeAvatar(bytes) }
            }
        }
    }
    return avatar.value
}

@Composable
internal fun AccountAvatar(user: AuthUser?, bitmap: Bitmap?, size: Dp, modifier: Modifier = Modifier) {
    val alpha = rememberContentReplacementMotion(Triple(user?.id, user?.avatarUrl, bitmap))
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(CinematicTheme.colors.elevatedSurface)
            .border(BorderStroke(1.dp, CinematicTheme.colors.divider), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), "Profile picture", Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }, contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Default.PersonOutline, "Profile picture placeholder", Modifier.size(size * 0.48f), tint = CinematicTheme.colors.accent)
        }
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val accent = if (destructive) CinematicTokens.Error else CinematicTokens.TextSecondary
    Row(
        modifier = Modifier.fillMaxWidth()
            .then(if (enabled) Modifier.cinematicCardAction(title, onClick) else Modifier.semantics { disabled() })
            .alpha(if (enabled) 1f else 0.55f)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = if (destructive) accent else CinematicTokens.TextPrimary,
                ),
            )
            if (description.isNotBlank()) {
                Text(
                    description,
                    style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                )
            }
        }
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = CinematicTokens.TextSecondary)
    }
}

@Composable
internal fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        shape = CinematicTheme.shapes.groupedSurface,
        color = CinematicTheme.colors.surface,
        border = BorderStroke(1.dp, CinematicTheme.colors.divider),
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SettingsRowDivider() {
    HorizontalDivider(color = CinematicTheme.colors.divider)
}
