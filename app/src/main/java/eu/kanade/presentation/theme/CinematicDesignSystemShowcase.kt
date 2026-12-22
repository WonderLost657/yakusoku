package eu.kanade.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** Development-only fixture. It is a preview, not an application destination. */
@Preview(name = "Design system v2")
@Composable
private fun CinematicDesignSystemShowcasePreview() = CinematicDesignSystemShowcase()

@Preview(name = "Design system v2 · large text", fontScale = 1.6f)
@Composable
private fun CinematicDesignSystemShowcaseLargeTextPreview() = CinematicDesignSystemShowcase()

@Composable
private fun CinematicDesignSystemShowcase() {
    TachiyomiPreviewTheme(isDark = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .verticalScroll(rememberScrollState())
                .padding(CinematicTokens.ScreenInsetCompact),
            verticalArrangement = Arrangement.spacedBy(CinematicTokens.RelatedSectionSpacing),
        ) {
            Text("Yakusoku", style = CinematicTokens.ScreenHeadingStyle, color = CinematicTokens.TextPrimary)
            ColorRoles()
            TypeRoles()
            Column(verticalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall)) {
                CinematicSectionHeader("Actions", modifier = Modifier.padding(horizontal = 0.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall)) {
                    CinematicPrimaryButton("Primary", onClick = {})
                    CinematicSecondaryButton("Secondary", onClick = {})
                }
                CinematicOutlinedButton("Outlined", onClick = {})
            }
            Row(horizontalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall)) {
                CinematicFilterChip(selected = true, onClick = {}, label = "Selected")
                CinematicFilterChip(selected = false, onClick = {}, label = "Filter")
            }
            Column(verticalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall)) {
                Text("Search", style = MaterialTheme.typography.titleMedium, color = CinematicTokens.TextPrimary)
                CinematicSearchField(query = "", onQueryChange = {
                }, label = "Search anime", placeholder = "Title or studio")
                CinematicSearchField(query = "Mushishi", onQueryChange = {
                }, label = "Search anime", clearLabel = "Clear search")
            }
            Column {
                CinematicSettingsRow(
                    title = "Autoplay next episode",
                    summary = "Continue to the next available episode",
                    selected = true,
                    onClick = {},
                    trailingContent = { enabled ->
                        Text("On", color = if (enabled) CinematicTokens.AccentGoldText else CinematicTokens.Disabled)
                    },
                )
                CinematicSettingsRow(title = "Disabled setting", summary = "Unavailable in this state", enabled = false)
            }
            Column(verticalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall)) {
                Text(
                    "Artwork and progress",
                    style = MaterialTheme.typography.titleMedium,
                    color = CinematicTokens.TextPrimary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall)) {
                    CinematicPosterCard(width = 96.dp) {
                        CinematicArtworkTransition(
                            key = CinematicArtworkTransitionKey(canonicalAnimeId = 1L),
                            artworkLoaded = false,
                            modifier = Modifier.fillMaxSize(),
                            fallbackContent = { CinematicArtworkFallback("Mushishi", Modifier.fillMaxSize()) },
                            artworkContent = { CinematicArtworkFallback("Mushishi", Modifier.fillMaxSize()) },
                        )
                    }
                    CinematicArtworkFallback(
                        title = "Continue Watching",
                        modifier = Modifier.size(width = 160.dp, height = 90.dp),
                        aspectRatio = 16f / 9f,
                        shape = CinematicTokens.ShapeLandscapeArtwork,
                    )
                }
                CinematicLinearProgressIndicator(
                    progress = 0.42f,
                    modifier = Modifier.fillMaxWidth().height(CinematicTokens.ProgressTrackHeight),
                )
                CinematicShimmerBox(Modifier.fillMaxWidth().height(12.dp))
            }
            CinematicEmptyState("No saved titles", subtitle = "Your library is ready for a title.")
            CinematicErrorState("Could not load preview data", title = "Preview error")
            MotionSample()
        }
    }
}

@Composable
private fun ColorRoles() {
    val roles = listOf(
        "Canvas" to CinematicTokens.Canvas,
        "Graphite" to CinematicTokens.Surface,
        "Elevated" to CinematicTokens.ElevatedGraphite,
        "Champagne" to CinematicTokens.AccentGold,
        "Success" to CinematicTokens.Success,
        "Warning" to CinematicTokens.Warning,
        "Error" to CinematicTokens.Error,
        "Disabled" to CinematicTokens.Disabled,
    )
    Column(verticalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall)) {
        Text("Color roles", style = MaterialTheme.typography.titleMedium, color = CinematicTokens.TextPrimary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall),
        ) {
            roles.forEach { (name, color) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.size(32.dp).background(color, CinematicTokens.ShapeSmall))
                    Text(name, style = CinematicTokens.MetadataStyle, color = CinematicTokens.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun TypeRoles() {
    Column(verticalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingTiny)) {
        Text("Typography", style = CinematicTokens.OverlineStyle, color = CinematicTokens.TextSecondary)
        Text("Display 34 / Page 28", style = CinematicTokens.DisplayHeroStyle, color = CinematicTokens.TextPrimary)
        Text(
            "Section 20 · Content 16",
            style = CinematicTokens.SectionHeadingStyle,
            color = CinematicTokens.TextPrimary,
        )
        Text(
            "Body 15 · Supporting 14 · Metadata 12",
            style = CinematicTokens.BodyLargeStyle,
            color = CinematicTokens.TextSecondary,
        )
        Text("12,480", style = CinematicTokens.NumericStyle, color = CinematicTokens.TextPrimary)
    }
}

@Composable
private fun MotionSample() {
    Column(verticalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall)) {
        Text("Motion", style = MaterialTheme.typography.titleMedium, color = CinematicTokens.TextPrimary)
        Text(
            "Press 90 ms · Selection 150 ms · Artwork 320 ms",
            style = CinematicTokens.MetadataStyle,
            color = CinematicTokens.TextSecondary,
        )
        CinematicPrimaryButton("Press feedback sample", onClick = {})
    }
}
