package eu.kanade.presentation.more.settings.screen.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicCardAction

@Composable
internal fun LocalProfileAvatar(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(CinematicTheme.colors.elevatedSurface)
            .border(BorderStroke(1.dp, CinematicTheme.colors.divider), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.PersonOutline,
            contentDescription = "Local profile",
            modifier = Modifier.size(size * 0.48f),
            tint = CinematicTheme.colors.accent,
        )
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
