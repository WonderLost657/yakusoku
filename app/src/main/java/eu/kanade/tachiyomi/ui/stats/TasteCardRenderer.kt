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

package eu.kanade.tachiyomi.ui.stats

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.presentation.theme.CinematicAppearanceColors
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.profile.LocalProfilePreferences
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToInt

data class TasteCardData(
    val profileName: String?,
    val animeCompleted: Int,
    val episodesWatched: Int,
    val mangaCompleted: Int,
    val chaptersRead: Int,
    val topGenres: List<Pair<String, Float>>,
    val signatureTitles: List<String>,
) {
    val isColdStart: Boolean
        get() = animeCompleted == 0 &&
            episodesWatched == 0 &&
            mangaCompleted == 0 &&
            chaptersRead == 0 &&
            topGenres.isEmpty() &&
            signatureTitles.isEmpty()

    companion object {
        const val FOOTER_TEXT = "100% Local-First · getyakusoku.vercel.app"
        const val CARD_WIDTH = 1080
        const val CARD_HEIGHT = 1350

        fun formatStatValue(value: Int): String = StatsCalculator.formatCount(value.coerceAtLeast(0))

        fun normalizeTopGenres(weights: Map<String, Double>, limit: Int = 5): List<Pair<String, Float>> {
            if (weights.isEmpty() || limit <= 0) return emptyList()
            val positives = weights.entries
                .mapNotNull { (key, value) ->
                    val cleaned = key.trim()
                    if (cleaned.isNotEmpty() && value > 0.0 && value.isFinite()) cleaned to value else null
                }
                .groupBy({ it.first.lowercase(Locale.ENGLISH) }, { it })
                .values
                .map { group ->
                    val label = group.first().first.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.ENGLISH) else ch.toString()
                    }
                    label to group.sumOf { it.second }
                }
                .sortedByDescending { it.second }
                .take(limit)
            val total = positives.sumOf { it.second }.takeIf { it > 0.0 } ?: return emptyList()
            return positives.map { (name, weight) ->
                name to (weight / total).toFloat().coerceIn(0f, 1f)
            }
        }

        fun pickSignatureTitles(
            rankedCandidates: List<Pair<String, Long>>,
            limit: Int = 3,
        ): List<String> {
            if (rankedCandidates.isEmpty() || limit <= 0) return emptyList()
            val seen = HashSet<String>()
            val result = mutableListOf<String>()
            for ((rawTitle, _) in rankedCandidates.sortedByDescending { it.second }) {
                val cleaned = rawTitle.trim()
                if (cleaned.isEmpty()) continue
                if (seen.add(cleaned.lowercase(Locale.ENGLISH))) {
                    result.add(cleaned)
                    if (result.size >= limit) break
                }
            }
            return result
        }

        fun fromRawStats(
            profileName: String?,
            animeCompleted: Int,
            episodesWatched: Int,
            mangaCompleted: Int,
            chaptersRead: Int,
            genreWeights: Map<String, Double>,
            signatureCandidates: List<Pair<String, Long>>,
        ): TasteCardData = TasteCardData(
            profileName = profileName?.trim()?.takeIf { it.isNotEmpty() },
            animeCompleted = animeCompleted.coerceAtLeast(0),
            episodesWatched = episodesWatched.coerceAtLeast(0),
            mangaCompleted = mangaCompleted.coerceAtLeast(0),
            chaptersRead = chaptersRead.coerceAtLeast(0),
            topGenres = normalizeTopGenres(genreWeights, limit = 5),
            signatureTitles = pickSignatureTitles(signatureCandidates, limit = 3),
        )
    }
}

data class TasteCardPalette(
    val isDark: Boolean,
    val canvasArgb: Int,
    val surfaceArgb: Int,
    val elevatedSurfaceArgb: Int,
    val dividerArgb: Int,
    val accentArgb: Int,
    val accentTextArgb: Int,
    val onAccentArgb: Int,
    val textPrimaryArgb: Int,
    val textSecondaryArgb: Int,
) {
    companion object {
        fun from(colors: CinematicAppearanceColors): TasteCardPalette = TasteCardPalette(
            isDark = colors.isDark,
            canvasArgb = colors.canvas.toArgb(),
            surfaceArgb = colors.surface.toArgb(),
            elevatedSurfaceArgb = colors.elevatedSurface.toArgb(),
            dividerArgb = colors.divider.toArgb(),
            accentArgb = colors.accent.toArgb(),
            accentTextArgb = colors.accentText.toArgb(),
            onAccentArgb = colors.onAccent.toArgb(),
            textPrimaryArgb = colors.textPrimary.toArgb(),
            textSecondaryArgb = colors.textSecondary.toArgb(),
        )
    }
}

object TasteCardRenderer {

    private const val FILE_NAME = "yakusoku_taste_card.png"

    suspend fun loadTasteCardData(): TasteCardData = withContext(Dispatchers.IO) {
        val profileName = runCatching {
            Injekt.get<LocalProfilePreferences>().effectiveProfileName()
        }.getOrNull()

        val libraryAnime = runCatching { Injekt.get<GetLibraryAnime>().await().distinctBy { it.id } }
            .getOrDefault(emptyList())
        val libraryManga = runCatching { Injekt.get<GetLibraryManga>().await().distinctBy { it.id } }
            .getOrDefault(emptyList())
        val history = runCatching { Injekt.get<GetAnimeHistory>().subscribe("").first() }
            .getOrDefault(emptyList())
        val feedback = runCatching { Injekt.get<FeedbackRepository>() }.getOrNull()

        withContext(Dispatchers.Default) {
            val animeCompleted = libraryAnime.count {
                it.anime.status.toInt() == SAnime.COMPLETED && it.totalCount > 0L && it.unseenCount == 0L
            }
            val episodesWatched = libraryAnime.sumOf { it.seenCount }.toInt()
            val mangaCompleted = libraryManga.count {
                it.manga.status.toInt() == SManga.COMPLETED && it.totalChapters > 0L && it.unreadCount == 0L
            }
            val chaptersRead = libraryManga.sumOf { it.readCount }.toInt()

            val combinedWeights = LinkedHashMap<String, Double>()
            if (libraryAnime.isNotEmpty() || history.isNotEmpty()) {
                val fbState = feedback?.state?.value
                val taste = LocalAnimeRecommendationEngine().buildTasteProfile(
                    library = libraryAnime,
                    history = history,
                    localAnimeById = libraryAnime.associate { it.id to it.anime },
                    feedback = fbState?.document?.records?.values.orEmpty(),
                    remoteModels = fbState?.document?.remoteModels
                        ?.filterKeys { it != feedback.deviceId }
                        ?.values
                        .orEmpty(),
                )
                taste.positiveGenreWeights.forEach { (g, w) ->
                    if (w > 0.0) combinedWeights[g] = (combinedWeights[g] ?: 0.0) + w
                }
            }
            libraryManga.forEach { entry ->
                val boost = if (entry.readCount > 0L) 1.5 else 0.75
                entry.manga.genre.orEmpty().forEach { genre ->
                    val key = genre.trim()
                    if (key.isNotEmpty()) {
                        combinedWeights[key] = (combinedWeights[key] ?: 0.0) + boost
                    }
                }
            }

            val signatureCandidates = buildList {
                libraryAnime.forEach { entry ->
                    val score = (if (entry.anime.favorite) 100L else 0L) +
                        entry.seenCount *
                        4L +
                        if (entry.anime.status.toInt() == SAnime.COMPLETED && entry.unseenCount == 0L) 20L else 0L
                    add(entry.anime.title to score)
                }
                libraryManga.forEach { entry ->
                    val score = (if (entry.manga.favorite) 100L else 0L) +
                        entry.readCount *
                        2L +
                        if (entry.manga.status.toInt() == SManga.COMPLETED && entry.unreadCount == 0L) 20L else 0L
                    add(entry.manga.title to score)
                }
            }

            TasteCardData.fromRawStats(
                profileName = profileName,
                animeCompleted = animeCompleted,
                episodesWatched = episodesWatched,
                mangaCompleted = mangaCompleted,
                chaptersRead = chaptersRead,
                genreWeights = combinedWeights,
                signatureCandidates = signatureCandidates,
            )
        }
    }

    suspend fun renderBitmap(
        data: TasteCardData,
        palette: TasteCardPalette,
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = TasteCardData.CARD_WIDTH
        val h = TasteCardData.CARD_HEIGHT
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Base vertical gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                h.toFloat(),
                palette.canvasArgb,
                palette.surfaceArgb,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Soft accent glow top-right
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.accentArgb, if (palette.isDark) 42 else 28)
        }
        canvas.drawCircle(w * 0.88f, h * 0.08f, 320f, glowPaint)

        // Subtle outer border frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = palette.dividerArgb
        }
        canvas.drawRoundRect(RectF(36f, 36f, w - 36f, h - 36f), 40f, 40f, framePaint)

        val padX = 80f
        var cursorY = 118f

        // Header: YAKUSOKU wordmark + TASTE PROFILE pill
        val wordmarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 44f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("YAKUSOKU", padX, cursorY, wordmarkPaint)

        val pillText = "TASTE PROFILE"
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 22f
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pillTextWidth = pillTextPaint.measureText(pillText)
        val pillRect = RectF(
            w - padX - pillTextWidth - 44f,
            cursorY - 40f,
            w - padX,
            cursorY + 12f,
        )
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.accentArgb, if (palette.isDark) 46 else 30)
        }
        val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = withAlpha(palette.accentArgb, 130)
        }
        canvas.drawRoundRect(pillRect, 100f, 100f, pillBgPaint)
        canvas.drawRoundRect(pillRect, 100f, 100f, pillStrokePaint)
        canvas.drawText(pillText, pillRect.left + 22f, pillRect.centerY() + 8f, pillTextPaint)

        // Optional local profile name
        if (!data.profileName.isNullOrBlank()) {
            cursorY += 56f
            val profilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textSecondaryArgb
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            canvas.drawText(ellipsize(data.profileName, profilePaint, w - padX * 2), padX, cursorY, profilePaint)
        }

        // Divider
        cursorY += 44f
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.dividerArgb
            strokeWidth = 2f
        }
        canvas.drawLine(padX, cursorY, w - padX, cursorY, dividerPaint)

        // 4-Stat Summary Row (2x2 clean tiles for crisp readability at 1080x1350)
        cursorY += 42f
        val gap = 22f
        val tileW = (w - padX * 2 - gap) / 2f
        val tileH = 128f
        val stats = listOf(
            "ANIME COMPLETED" to TasteCardData.formatStatValue(data.animeCompleted),
            "EPISODES WATCHED" to TasteCardData.formatStatValue(data.episodesWatched),
            "MANGA COMPLETED" to TasteCardData.formatStatValue(data.mangaCompleted),
            "CHAPTERS READ" to TasteCardData.formatStatValue(data.chaptersRead),
        )
        val tileBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.elevatedSurfaceArgb }
        val statValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val statLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 20f
            letterSpacing = 0.06f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        stats.forEachIndexed { idx, (label, value) ->
            val col = idx % 2
            val row = idx / 2
            val left = padX + col * (tileW + gap)
            val top = cursorY + row * (tileH + gap)
            val rect = RectF(left, top, left + tileW, top + tileH)
            canvas.drawRoundRect(rect, 24f, 24f, tileBgPaint)
            canvas.drawRoundRect(rect, 24f, 24f, dividerPaint.apply { style = Paint.Style.STROKE })
            canvas.drawText(value, left + 28f, top + 62f, statValuePaint)
            canvas.drawText(label, left + 28f, top + 98f, statLabelPaint)
        }
        dividerPaint.style = Paint.Style.FILL
        cursorY += tileH * 2 + gap + 58f

        // Top 5 Genres section
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 24f
            letterSpacing = 0.10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("TOP GENRES", padX, cursorY, sectionPaint)
        cursorY += 36f

        val genreNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val genrePctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 26f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.dividerArgb }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accentArgb }
        val emptyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        if (data.topGenres.isEmpty()) {
            canvas.drawText(
                "Start watching or reading to build your genre profile.",
                padX,
                cursorY + 26f,
                emptyTextPaint,
            )
            cursorY += 100f
        } else {
            val barWidth = w - padX * 2
            data.topGenres.take(5).forEach { (genre, fraction) ->
                val pct = (fraction.coerceIn(0f, 1f) * 100f).roundToInt()
                canvas.drawText(ellipsize(genre, genreNamePaint, barWidth - 96f), padX, cursorY + 24f, genreNamePaint)
                canvas.drawText("$pct%", w - padX, cursorY + 24f, genrePctPaint)
                val barTop = cursorY + 38f
                val barRect = RectF(padX, barTop, padX + barWidth, barTop + 16f)
                canvas.drawRoundRect(barRect, 8f, 8f, trackPaint)
                val fillW = (barWidth * fraction.coerceIn(0.04f, 1f))
                val fillRect = RectF(padX, barTop, padX + fillW, barTop + 16f)
                canvas.drawRoundRect(fillRect, 8f, 8f, barPaint)
                cursorY += 76f
            }
        }

        cursorY += 32f
        canvas.drawText("SIGNATURE TITLES", padX, cursorY, sectionPaint)
        cursorY += 34f

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onAccentArgb
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 29f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        if (data.signatureTitles.isEmpty()) {
            canvas.drawText("Your favorite titles will appear here.", padX, cursorY + 32f, emptyTextPaint)
        } else {
            data.signatureTitles.take(3).forEachIndexed { idx, title ->
                val rowRect = RectF(padX, cursorY, w - padX, cursorY + 68f)
                canvas.drawRoundRect(rowRect, 18f, 18f, tileBgPaint)
                val cx = padX + 38f
                val cy = rowRect.centerY()
                canvas.drawCircle(cx, cy, 20f, barPaint)
                canvas.drawText("${idx + 1}", cx, cy + 9f, badgeTextPaint)
                canvas.drawText(
                    ellipsize(title, titleTextPaint, rowRect.width() - 96f),
                    padX + 76f,
                    cy + 10f,
                    titleTextPaint,
                )
                cursorY += 82f
            }
        }

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 22f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.04f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        canvas.drawText(TasteCardData.FOOTER_TEXT, w / 2f, h - 74f, footerPaint)

        bitmap
    }

    suspend fun renderAndShare(
        context: Context,
        data: TasteCardData,
        palette: TasteCardPalette,
    ) {
        val bitmap = renderBitmap(data, palette)
        val file = withContext(Dispatchers.IO) {
            val outFile = File(context.cacheDir, FILE_NAME)
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            bitmap.recycle()
            outFile
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Taste Card").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return (alpha.coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return if (end <= 0) ellipsis else text.substring(0, end).trimEnd() + ellipsis
    }
}
