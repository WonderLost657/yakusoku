package eu.kanade.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import eu.kanade.domain.entries.anime.model.hasCustomBackground
import eu.kanade.domain.entries.anime.model.hasCustomCover
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.tachiyomi.data.coil.useBackground
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import tachiyomi.domain.entries.anime.interactor.GetAnime
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.max

internal fun canFillHero(sourceWidth: Int, sourceHeight: Int, targetWidth: Float, targetHeight: Float): Boolean {
    if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) return false
    val scale = max(targetWidth / sourceWidth, targetHeight / sourceHeight)
    val retainedArea = (targetWidth / scale) * (targetHeight / scale) / (sourceWidth.toFloat() * sourceHeight)
    return scale <= 1f && retainedArea >= 0.5f
}

internal fun heroArtworkSources(customBackground: Any?, customCover: Any?, banner: Any?, poster: Any?) =
    (customBackground ?: customCover ?: banner) to (customCover ?: poster)

@Composable
internal fun HeroArtwork(item: HomeMediaItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val localAnime by produceState<tachiyomi.domain.entries.anime.model.Anime?>(null, item.localAnimeId) {
        val id = item.localAnimeId ?: return@produceState
        val lookup = runCatching { Injekt.get<GetAnime>() }.getOrNull() ?: return@produceState
        lookup.subscribe(id).collect { value = it }
    }
    val customCover = localAnime?.takeIf { it.hasCustomCover(Injekt.get()) }
    val customBackground = localAnime?.takeIf { it.hasCustomBackground(Injekt.get()) }?.let { anime ->
        ImageRequest.Builder(context).data(anime).useBackground(true).build()
    }
    val sources = heroArtworkSources(customBackground, customCover, item.bannerUrl, item.coverUrl)
    HeroArtworkLayers(sources.first, sources.second, modifier)
}

/** A covering layer is present for the entire lifetime, including loading and failure. */
@Composable
internal fun HeroArtworkLayers(banner: Any?, poster: Any?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val motion = cinematicMotionEnabled()
    var bannerFailed by remember(banner, poster) { mutableStateOf(false) }
    BoxWithConstraints(modifier.clipToBounds().testTag("hero_artwork")) {
        val density = LocalDensity.current
        val width = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val height = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
        val request = remember(banner, poster, bannerFailed, width, height, motion, context) {
            val image = if (bannerFailed) poster else banner ?: poster
            (if (image is ImageRequest) image.newBuilder() else ImageRequest.Builder(context).data(image))
                .size(width, height).scale(Scale.FILL)
                .crossfade(if (motion) CinematicTokens.DurationFastMs else 0).build()
        }
        Box(Modifier.fillMaxSize().testTag("hero_background").background(CinematicTokens.SurfaceContainerLowest))
        AsyncImage(
            model = request,
            onError = { bannerFailed = true },
            onSuccess = { result ->
                // A very wide remote banner cannot compose a tall phone stage. Prefer the real
                // poster rather than adding a fitted poster and a costly blurred extension.
                // Explicit custom artwork (Anime/ImageRequest) keeps the user's choice.
                if (!bannerFailed && banner is String && poster != null && banner != poster &&
                    !canFillHero(result.result.image.width, result.result.image.height, width.toFloat(), height.toFloat())
                ) {
                    bannerFailed = true
                }
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize().testTag("hero_covering_image"),
        )
    }
}
