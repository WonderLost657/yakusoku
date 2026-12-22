package eu.kanade.presentation.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import coil3.decode.DataSource
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import eu.kanade.domain.entries.anime.model.hasCustomBackground
import eu.kanade.domain.entries.anime.model.hasCustomCover
import eu.kanade.presentation.theme.CinematicTokens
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
    return scale <= 1.25f && retainedArea >= 0.12f
}

private fun usableArtwork(value: Any?): Any? = if (value is String) value.trim().takeIf { it.isNotEmpty() } else value

internal fun heroArtworkSources(
    customBackground: Any?,
    customCover: Any?,
    banner: Any?,
    poster: Any?,
): Pair<Any?, Any?> =
    (usableArtwork(customBackground) ?: usableArtwork(banner) ?: usableArtwork(customCover)) to
        (usableArtwork(customCover) ?: usableArtwork(poster))

/** Compare real decoded pixel coverage, never a guessed resolution inferred from URL names. */
internal fun heroArtworkScore(w: Int, h: Int, width: Int, height: Int): Float {
    if (w <= 0 || h <= 0 || width <= 0 || height <= 0) return 0f
    if (w >= h && canFillHero(w, h, width.toFloat(), height.toFloat())) return 2f
    val scale = minOf(1f, width.toFloat() / w, height.toFloat() / h)
    return (w * scale / width) * (h * scale / height)
}

internal fun heroContentScale(w: Int, h: Int, width: Int, height: Int): ContentScale =
    if (w >= h && canFillHero(w, h, width.toFloat(), height.toFloat())) ContentScale.Crop else ContentScale.Inside

@Composable
internal fun HeroArtwork(item: HomeMediaItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val localAnime by produceState<tachiyomi.domain.entries.anime.model.Anime?>(null, item.localAnimeId) {
        val id = item.localAnimeId ?: return@produceState
        val lookup = runCatching { Injekt.get<GetAnime>() }.getOrNull() ?: return@produceState
        lookup.subscribe(id).collect { value = it }
    }
    val customCover = remember(localAnime) { localAnime?.takeIf { it.hasCustomCover(Injekt.get()) } }
    val customBackground = remember(localAnime, context) {
        localAnime?.takeIf { it.hasCustomBackground(Injekt.get()) }?.let { anime ->
            ImageRequest.Builder(context).data(anime).useBackground(true).build()
        }
    }
    val sources = heroArtworkSources(
        customBackground,
        customCover,
        item.bannerUrl ?: localAnime?.backgroundUrl,
        item.coverUrl,
    )
    HeroArtworkLayers(sources.first, sources.second, modifier)
}

/** At most two bounded requests. Background and foreground share the same painter/bitmap. */
@Composable
internal fun HeroArtworkLayers(banner: Any?, poster: Any?, modifier: Modifier = Modifier) {
    val motion = eu.kanade.presentation.theme.cinematicMotionEnabled()
    val context = LocalContext.current
    val primary = usableArtwork(banner) ?: usableArtwork(poster)
    val secondary = usableArtwork(poster)?.takeUnless { it == primary }
    BoxWithConstraints(modifier.clipToBounds().testTag("hero_artwork")) {
        val density = LocalDensity.current
        val width = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val height = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
        var dimensions by remember(
            primary,
            secondary,
            width,
            height,
        ) { mutableStateOf(emptyMap<Int, Pair<Int, Int>>()) }
        var failed by remember(primary, secondary, width, height) { mutableStateOf(emptySet<Int>()) }
        var memoryHits by remember(primary, secondary, width, height) { mutableStateOf(emptySet<Int>()) }
        val first = dimensions[0]
        val inspectFallback = 0 in failed ||
            (
                primary is String &&
                    first != null &&
                    heroContentScale(first.first, first.second, width, height) != ContentScale.Crop
                )
        val best = dimensions.filterKeys { it !in failed }.maxByOrNull {
            heroArtworkScore(it.value.first, it.value.second, width, height)
        }?.key ?: 0
        Box(
            Modifier.fillMaxSize().testTag("hero_background").background(
                Brush.linearGradient(
                    listOf(CinematicTokens.SecondaryContainer, CinematicTokens.SurfaceContainerLowest),
                ),
            ),
        )
        Box(Modifier.fillMaxSize().testTag("hero_covering_image")) {
            listOf(primary, secondary).forEachIndexed { index, image ->
                if (image != null && (index == 0 || inspectFallback)) {
                    key(index, image) {
                        val request = remember(image, width, height, context) {
                            val builder = if (image is ImageRequest) {
                                image.newBuilder()
                            } else {
                                ImageRequest.Builder(context).data(image)
                            }
                            builder
                                .size(width.coerceAtMost(2048), height.coerceAtMost(2048))
                                .scale(Scale.FILL)
                                .precision(Precision.INEXACT)
                                .apply {
                                    if (image is String) {
                                        memoryCacheKey(
                                            "home-hero-composition-v2:$image:$width:$height",
                                        )
                                    }
                                }
                                // One shared finite fade, rather than two independent bitmap crossfades.
                                .crossfade(false)
                                .build()
                        }
                        val painter = rememberAsyncImagePainter(
                            model = request,
                            onError = { failed = failed + index },
                            onSuccess = {
                                val pair = it.result.image.width to it.result.image.height
                                dimensions = dimensions + (index to pair)
                                if (it.result.dataSource == DataSource.MEMORY_CACHE) {
                                    memoryHits = memoryHits + index
                                }
                            },
                        )
                        val size = dimensions[index]
                        val visible = index == best && index !in failed && size != null
                        val opacity = animateFloatAsState(
                            targetValue = if (visible) 1f else 0f,
                            animationSpec = if (!motion || index in memoryHits) {
                                snap()
                            } else {
                                tween(
                                    CinematicTokens.DurationArtworkMs,
                                    easing = CinematicTokens.EasingDecelerate,
                                )
                            },
                            label = "heroArtworkReveal",
                        )
                        if (size != null) {
                            HeroArtworkComposition(
                                painter,
                                size.first,
                                size.second,
                                Modifier.fillMaxSize().testTag(
                                    if (visible) "hero_selected_$index" else "hero_candidate_$index",
                                )
                                    .graphicsLayer { alpha = opacity.value },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Portrait art is a composition, not an intrinsic-size image in a wide empty box. */
@Composable
internal fun HeroArtworkComposition(
    painter: Painter,
    imageWidth: Int,
    imageHeight: Int,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val width = with(density) { maxWidth.toPx() }.toInt()
        val height = with(density) { maxHeight.toPx() }.toInt()
        val landscape = heroContentScale(imageWidth, imageHeight, width, height) == ContentScale.Crop
        if (landscape) {
            Image(
                painter,
                null,
                Modifier.fillMaxSize().testTag("hero_landscape"),
                alignment = Alignment.Center,
                contentScale = ContentScale.Crop,
            )
        } else {
            // A subdued full-bleed texture masks limited source resolution; no runtime blur.
            Image(
                painter,
                null,
                Modifier.fillMaxSize().graphicsLayer { alpha = 0.50f }.testTag("hero_portrait_backdrop"),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        listOf(
                            CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.60f),
                            Color.Transparent,
                        ),
                    ),
                ),
            )
            val availableHeight = (maxHeight - 80.dp).coerceAtLeast(0.dp)
            val pixelWidth = with(density) { (imageWidth * 1.2f).toDp() }
            val foregroundWidth = minOf(
                maxWidth * 0.58f,
                availableHeight * imageWidth / imageHeight.coerceAtLeast(1),
                pixelWidth,
            )
            // Do not expose a tiny low-resolution poster as a floating miniature.
            val minFgWidth = minOf(maxWidth * 0.32f, 160.dp)
            if (imageHeight > imageWidth && foregroundWidth >= minFgWidth && availableHeight >= 96.dp) {
                Image(
                    painter,
                    null,
                    Modifier.align(Alignment.CenterEnd).padding(top = 64.dp, end = 16.dp, bottom = 16.dp)
                        .width(foregroundWidth).aspectRatio(imageWidth.toFloat() / imageHeight)
                        .clip(CinematicTokens.ShapePoster).testTag("hero_portrait_foreground"),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        // Controlled bottom gradient preserves legibility while fading cleanly into #090B0F
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.45f to Color.Transparent,
                    1f to CinematicTokens.Canvas,
                ),
            ),
        )
    }
}
