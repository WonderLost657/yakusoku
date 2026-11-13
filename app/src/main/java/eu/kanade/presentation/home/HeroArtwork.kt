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
import eu.kanade.tachiyomi.data.coil.useBackground
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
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
    val density = LocalDensity.current
    val motion = cinematicMotionEnabled()
    var dimensions by remember(banner) { mutableStateOf<Pair<Int, Int>?>(null) }
    val background = banner ?: poster
    val request = remember(background, motion, context) {
        (if (background is ImageRequest) background.newBuilder() else ImageRequest.Builder(context).data(background))
            .size(2560, 1440).scale(Scale.FIT).precision(Precision.EXACT)
            .crossfade(if (motion) CinematicTokens.DurationFastMs else 0).build()
    }
    BoxWithConstraints(modifier.clipToBounds().testTag("hero_artwork")) {
        Box(Modifier.fillMaxSize().testTag("hero_background").background(Brush.linearGradient(
            listOf(CinematicTokens.CoralContainer, CinematicTokens.Surface, CinematicTokens.ElevatedSurface),
        )))
        val suitable = dimensions?.let {
            canFillHero(it.first, it.second, with(density) { maxWidth.toPx() }, with(density) { maxHeight.toPx() })
        } == true
        val layered = poster != null && !suitable
        // Never replace coverage with a fitted strip. The sharp layer retains aspect ratio;
        // only its background extension is softened when a separate poster is available.
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onSuccess = { dimensions = it.result.image.width to it.result.image.height },
            modifier = Modifier.fillMaxSize().testTag("hero_covering_image").then(
                if (layered) Modifier.graphicsLayer { scaleX = 1.1f; scaleY = 1.1f }.blur(16.dp) else Modifier),
        )
        if (layered) {
            AsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterEnd,
                modifier = Modifier.testTag("hero_foreground").fillMaxHeight(0.94f).fillMaxWidth(0.84f).align(Alignment.TopEnd),
            )
        }
    }
}
