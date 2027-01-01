/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.presentation.theme

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import eu.kanade.domain.ui.UiPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import android.graphics.Color as AndroidColor

data class ExtractedCoverAccent(
    val accentArgb: Int,
    val accentTextArgb: Int,
    val onAccentArgb: Int,
) {
    val accent: Color get() = Color(accentArgb)
    val accentText: Color get() = Color(accentTextArgb)
    val onAccent: Color get() = Color(onAccentArgb)
}

/**
 * Pure-Kotlin cover accent extractor (zero androidx.palette dependency).
 * Picks the dominant vibrant hue from sampled ARGB pixels while ignoring near-black,
 * near-white, and desaturated grays, and clamps HSV values for WCAG readability.
 */
object CoverAccentExtractor {

    private const val BUCKET_COUNT = 24
    private const val MAX_CACHE_SIZE = 64
    private const val MIN_TOTAL_WEIGHT = 4.0f
    private const val SAMPLE_SIZE_PX = 64

    private val cache = object : LinkedHashMap<String, ExtractedCoverAccent>(MAX_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ExtractedCoverAccent>?): Boolean {
            return size > MAX_CACHE_SIZE
        }
    }

    @Synchronized
    fun getCached(key: String, isDark: Boolean): ExtractedCoverAccent? = cache["$key|$isDark"]

    @Synchronized
    fun putCached(key: String, isDark: Boolean, value: ExtractedCoverAccent) {
        cache["$key|$isDark"] = value
    }

    @Synchronized
    fun clearCache() {
        cache.clear()
    }

    /**
     * Pure JVM-safe extraction from ARGB pixels.
     * Returns null when image is neutral/gray/near-black/near-white or empty.
     */
    fun extractFromPixels(pixels: IntArray, isDark: Boolean): ExtractedCoverAccent? {
        if (pixels.isEmpty()) return null

        val bucketWeights = FloatArray(BUCKET_COUNT)
        val bucketSin = FloatArray(BUCKET_COUNT)
        val bucketCos = FloatArray(BUCKET_COUNT)
        var totalWeight = 0f

        for (argb in pixels) {
            val alpha = (argb ushr 24) and 0xFF
            if (alpha < 128) continue
            val r = ((argb ushr 16) and 0xFF) / 255f
            val g = ((argb ushr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f

            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val delta = maxC - minC
            val v = maxC
            val s = if (maxC > 0f) delta / maxC else 0f

            // Ignore near-black, near-white, and desaturated grays.
            if (v < 0.15f) continue
            if (v > 0.92f && s < 0.12f) continue
            if (s < 0.18f || delta < 0.05f) continue

            val hueDeg = computeHueDegrees(r, g, b, maxC, delta)
            val bucket = ((hueDeg / 360f) * BUCKET_COUNT).toInt().coerceIn(0, BUCKET_COUNT - 1)
            val weight = s * (0.45f + 0.55f * v)
            val rad = hueDeg * (PI.toFloat() / 180f)

            bucketWeights[bucket] += weight
            bucketSin[bucket] += sin(rad) * weight
            bucketCos[bucket] += cos(rad) * weight
            totalWeight += weight
        }

        if (totalWeight < MIN_TOTAL_WEIGHT) return null

        var bestBucket = 0
        var bestWeight = -1f
        for (i in 0 until BUCKET_COUNT) {
            if (bucketWeights[i] > bestWeight) {
                bestWeight = bucketWeights[i]
                bestBucket = i
            }
        }
        if (bestWeight <= 0f) return null

        var avgHue = (atan2(bucketSin[bestBucket], bucketCos[bestBucket]) * (180f / PI.toFloat()))
        if (avgHue < 0f) avgHue += 360f

        val rawSat = (bestWeight / totalWeight).coerceIn(0.2f, 1f)
        val accentArgb: Int
        val accentTextArgb: Int
        if (isDark) {
            var s = (0.42f + rawSat * 0.28f).coerceIn(0.42f, 0.72f)
            var v = 0.84f
            var candidate = hsvToArgb(avgHue, s, v)
            var tries = 0
            while (tries < 12 && contrastRatioArgb(pickContrastingOnAccentArgb(candidate), candidate) < 4.5) {
                v = (v + 0.02f).coerceAtMost(0.96f)
                s = (s - 0.04f).coerceAtLeast(0.28f)
                candidate = hsvToArgb(avgHue, s, v)
                tries++
            }
            accentArgb = candidate

            var ts = (s * 0.72f).coerceIn(0.24f, 0.56f)
            var tv = 0.94f
            var textCandidate = hsvToArgb(avgHue, ts, tv)
            tries = 0
            while (tries < 10 && contrastRatioArgb(textCandidate, 0xFF090B0F.toInt()) < 4.5) {
                ts = (ts - 0.04f).coerceAtLeast(0.18f)
                tv = (tv + 0.02f).coerceAtMost(0.98f)
                textCandidate = hsvToArgb(avgHue, ts, tv)
                tries++
            }
            accentTextArgb = textCandidate
        } else {
            val s = (0.52f + rawSat * 0.26f).coerceIn(0.50f, 0.78f)
            var v = 0.44f
            var candidate = hsvToArgb(avgHue, s, v)
            var tries = 0
            while (tries < 12 && contrastRatioArgb(pickContrastingOnAccentArgb(candidate), candidate) < 4.5) {
                v = (v - 0.03f).coerceAtLeast(0.22f)
                candidate = hsvToArgb(avgHue, s, v)
                tries++
            }
            accentArgb = candidate

            val ts = (s * 1.05f).coerceIn(0.52f, 0.84f)
            var tv = 0.34f
            var textCandidate = hsvToArgb(avgHue, ts, tv)
            tries = 0
            while (tries < 10 && contrastRatioArgb(textCandidate, 0xFFF7F5F2.toInt()) < 4.5) {
                tv = (tv - 0.03f).coerceAtLeast(0.18f)
                textCandidate = hsvToArgb(avgHue, ts, tv)
                tries++
            }
            accentTextArgb = textCandidate
        }
        val onAccentArgb = pickContrastingOnAccentArgb(accentArgb)

        return ExtractedCoverAccent(
            accentArgb = accentArgb,
            accentTextArgb = accentTextArgb,
            onAccentArgb = onAccentArgb,
        )
    }

    fun extractFromBitmap(bitmap: Bitmap, isDark: Boolean): ExtractedCoverAccent? {
        val scaled = if (bitmap.width > SAMPLE_SIZE_PX || bitmap.height > SAMPLE_SIZE_PX) {
            val scale = SAMPLE_SIZE_PX.toFloat() / max(bitmap.width, bitmap.height).toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        if (scaled !== bitmap) scaled.recycle()
        return extractFromPixels(pixels, isDark)
    }

    fun pickContrastingOnAccent(accent: Color): Color {
        val lum = accent.luminance()
        val whiteContrast = (1.0f + 0.05f) / (lum + 0.05f)
        val darkInk = Color(0xFF14171D)
        val darkContrast = (lum + 0.05f) / (darkInk.luminance() + 0.05f)
        return if (darkContrast >= whiteContrast) darkInk else Color.White
    }

    fun pickContrastingOnAccentArgb(argb: Int): Int {
        val lum = relativeLuminanceArgb(argb)
        val whiteContrast = (1.0 + 0.05) / (lum + 0.05)
        val darkLum = relativeLuminanceArgb(0xFF14171D.toInt())
        val darkContrast = (lum + 0.05) / (darkLum + 0.05)
        return if (darkContrast >= whiteContrast) 0xFF14171D.toInt() else AndroidColor.WHITE
    }

    fun contrastRatioArgb(fgArgb: Int, bgArgb: Int): Double {
        val l1 = relativeLuminanceArgb(fgArgb)
        val l2 = relativeLuminanceArgb(bgArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminanceArgb(argb: Int): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = channel((argb ushr 16) and 0xFF)
        val g = channel((argb ushr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun computeHueDegrees(r: Float, g: Float, b: Float, maxC: Float, delta: Float): Float {
        val raw = when (maxC) {
            r -> ((g - b) / delta) % 6f
            g -> ((b - r) / delta) + 2f
            else -> ((r - g) / delta) + 4f
        }
        val deg = raw * 60f
        return if (deg < 0f) deg + 360f else deg
    }

    fun hsvToArgb(hueDeg: Float, saturation: Float, value: Float): Int {
        val h = ((hueDeg % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).toInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).toInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}

/**
 * Wraps detail screen content in a local [LocalCinematicAppearance] override derived
 * from cover artwork when the user enables Adaptive Cover Accent.
 * Never mutates global [CinematicTokens] so exiting the detail screen leaves the rest of the app unchanged.
 */
@Composable
fun AdaptiveCoverAccentProvider(
    coverModel: Any?,
    coverCacheKey: String?,
    content: @Composable () -> Unit,
) {
    val uiPreferences = remember { runCatching { Injekt.get<UiPreferences>() }.getOrNull() }
    val enabled = uiPreferences?.adaptiveCoverAccent()?.collectAsState()?.value ?: false
    val baseAppearance = LocalCinematicAppearance.current
    val isDark = baseAppearance.colors.isDark
    val context = LocalContext.current

    var extracted by remember(coverCacheKey, isDark, enabled) {
        mutableStateOf(
            if (enabled && !coverCacheKey.isNullOrBlank()) {
                CoverAccentExtractor.getCached(coverCacheKey, isDark)
            } else {
                null
            },
        )
    }

    LaunchedEffect(coverModel, coverCacheKey, isDark, enabled) {
        if (!enabled || coverModel == null || coverCacheKey.isNullOrBlank()) {
            extracted = null
            return@LaunchedEffect
        }
        CoverAccentExtractor.getCached(coverCacheKey, isDark)?.let {
            extracted = it
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.Default) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(coverModel)
                    .size(64, 64)
                    .allowHardware(false)
                    .build()
                val outcome = context.imageLoader.execute(request)
                val bitmap = (outcome as? SuccessResult)?.image?.toBitmap() ?: return@runCatching null
                CoverAccentExtractor.extractFromBitmap(bitmap, isDark)?.also {
                    CoverAccentExtractor.putCached(coverCacheKey, isDark, it)
                }
            }.getOrNull()
        }
        extracted = result
    }

    val motionEnabled = cinematicMotionEnabled()
    val targetAccent = extracted?.accent ?: baseAppearance.colors.accent
    val targetAccentText = extracted?.accentText ?: baseAppearance.colors.accentText
    val targetOnAccent = extracted?.onAccent ?: baseAppearance.colors.onAccent

    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = if (motionEnabled) 260 else 0),
        label = "adaptiveAccent",
    )
    val animatedAccentText by animateColorAsState(
        targetValue = targetAccentText,
        animationSpec = tween(durationMillis = if (motionEnabled) 260 else 0),
        label = "adaptiveAccentText",
    )
    val animatedOnAccent by animateColorAsState(
        targetValue = targetOnAccent,
        animationSpec = tween(durationMillis = if (motionEnabled) 260 else 0),
        label = "adaptiveOnAccent",
    )

    val effectiveAppearance = if (enabled && extracted != null) {
        baseAppearance.withAccentOverride(
            accent = animatedAccent,
            accentText = animatedAccentText,
            onAccent = animatedOnAccent,
        )
    } else {
        baseAppearance
    }

    val effectiveColorScheme = if (enabled && extracted != null) {
        applyCinematicAppearance(MaterialTheme.colorScheme, effectiveAppearance, isDark)
    } else {
        MaterialTheme.colorScheme
    }

    CompositionLocalProvider(LocalCinematicAppearance provides effectiveAppearance) {
        MaterialTheme(colorScheme = effectiveColorScheme) {
            content()
        }
    }
}
