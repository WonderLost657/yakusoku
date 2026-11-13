package eu.kanade.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import coil3.request.crossfade
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlin.math.max
import kotlin.math.min

/** Source geometry, not URL presence, decides whether artwork can fill the hero. */
internal fun canFillHero(sourceWidth: Int, sourceHeight: Int, targetWidth: Float, targetHeight: Float): Boolean {
    if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) return false
    val scale = max(targetWidth / sourceWidth, targetHeight / sourceHeight)
    val retainedArea = (targetWidth / scale) * (targetHeight / scale) / (sourceWidth.toFloat() * sourceHeight)
    return scale <= 1f && retainedArea >= 0.5f
}

@Composable
internal fun HeroArtwork(item: HomeMediaItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val motionEnabled = cinematicMotionEnabled()
    var posterDimensions by remember(item.coverUrl) { mutableStateOf<Pair<Int, Int>?>(null) }
    var dimensions by remember(item.bannerUrl) { mutableStateOf<Pair<Int, Int>?>(null) }
    BoxWithConstraints(modifier.background(CinematicTokens.Surface)) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val fullBleed = dimensions?.let { canFillHero(it.first, it.second, widthPx, heightPx) } == true
        // Bound decoding independently of the tall target, preserving source aspect ratio.
        // Suitability uses the available decoded pixels conservatively. No custom cache keys.
        val request = remember(item.bannerUrl, context, motionEnabled) {
            ImageRequest.Builder(context).data(item.bannerUrl).size(2560, 1440).scale(Scale.FIT).precision(Precision.EXACT)
                .crossfade(if (motionEnabled) CinematicTokens.DurationFastMs else 0).build()
        }
        if (!item.bannerUrl.isNullOrBlank()) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = if (fullBleed) ContentScale.Crop else ContentScale.Fit,
                alignment = Alignment.TopCenter,
                onSuccess = { dimensions = it.result.image.width to it.result.image.height },
                modifier = if (fullBleed) Modifier.fillMaxSize() else {
                    val sourceWidth = dimensions?.first?.toFloat() ?: widthPx
                    val bandWidth = with(density) { min(sourceWidth, widthPx).toDp() }
                    Modifier.width(bandWidth).height(160.dp).align(Alignment.TopCenter)
                },
            )
        }
        if (!fullBleed) {
            // A bounded poster and quiet canvas replace destructive full-screen poster enlargement.
            AsyncImage(
                model = item.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { posterDimensions = it.result.image.width to it.result.image.height },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 20.dp)
                    .widthIn(max = with(density) { (posterDimensions?.first ?: 420).toDp() }.coerceAtMost(140.dp)).fillMaxHeight(0.52f).aspectRatio(2f / 3f),
            )
        }
    }
}
