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
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.presentation.theme.CinematicAppearanceColors
import eu.kanade.tachiyomi.data.profile.LocalProfilePreferences
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.contentsense.repository.ContentSenseRepository
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.history.manga.interactor.GetTotalReadDuration
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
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

    private const val CARD_PADDING_X = 80f

    suspend fun loadWrappedData(): YakusokuWrappedData = withContext(Dispatchers.IO) {
        val profileName = runCatching {
            Injekt.get<LocalProfilePreferences>().effectiveProfileName()
        }.getOrNull()

        val libraryAnime = runCatching { Injekt.get<GetLibraryAnime>().await().distinctBy { it.id } }
            .getOrDefault(emptyList())
        val libraryManga = runCatching { Injekt.get<GetLibraryManga>().await().distinctBy { it.id } }
            .getOrDefault(emptyList())
        val animeHistory = runCatching { Injekt.get<GetAnimeHistory>().subscribe("").first() }
            .getOrDefault(emptyList())
        val mangaHistory = runCatching { Injekt.get<GetMangaHistory>().subscribe("").first() }
            .getOrDefault(emptyList())
        val feedback = runCatching { Injekt.get<FeedbackRepository>() }.getOrNull()
        val trackerSnapshot = runCatching { Injekt.get<TrackerTasteSnapshotStore>().load() }.getOrNull()

        val yearByAnilist = LinkedHashMap<Long, Int>()
        val formatByAnilist = LinkedHashMap<Long, String>()
        runCatching {
            Injekt.get<ContentSenseRepository>().getAllAnimeProfiles().forEach { profile ->
                val anilistId = profile.identity.anilistId?.toLong()
                    ?: profile.canonicalAnimeKey.removePrefix("anilist:").toLongOrNull()
                if (anilistId != null && anilistId > 0L) {
                    profile.seasonYear?.let { yearByAnilist[anilistId] = it }
                    profile.format?.takeIf { it.isNotBlank() }?.let { formatByAnilist[anilistId] = it }
                }
            }
        }

        // Prefer exact ViewingIntelligence active_ms per animeId, then episode recorded ms.
        val recordedAnimeWatchMs = LinkedHashMap<Long, Long>()
        runCatching {
            val db = Injekt.get<AnimeDatabaseHandler>()
            db.awaitList { viewing_intelligenceQueries.animeRows(Long.MAX_VALUE, 0L) }.forEach { row ->
                val id = row.anime_id ?: return@forEach
                val activeMs = row.active_ms ?: 0L
                if (activeMs > 0L) {
                    recordedAnimeWatchMs[id] = (recordedAnimeWatchMs[id] ?: 0L) + activeMs
                }
            }
        }
        runCatching {
            val getEpisodes = Injekt.get<GetEpisodesByAnimeId>()
            for (entry in libraryAnime) {
                if ((recordedAnimeWatchMs[entry.id] ?: 0L) > 0L) continue
                val episodeMs = getEpisodes.await(entry.id).sumOf { ep ->
                    if (ep.seen) ep.totalSeconds.coerceAtLeast(0L) else ep.lastSecondSeen.coerceAtLeast(0L)
                }
                if (episodeMs > 0L) {
                    recordedAnimeWatchMs[entry.id] = episodeMs
                }
            }
        }

        val recordedMangaReadMs = LinkedHashMap<Long, Long>()
        mangaHistory.forEach { h ->
            if (h.readDuration > 0L) {
                recordedMangaReadMs[h.mangaId] = (recordedMangaReadMs[h.mangaId] ?: 0L) + h.readDuration
            }
        }
        val totalMangaReadMs = runCatching { Injekt.get<GetTotalReadDuration>().await() }.getOrDefault(0L)

        withContext(Dispatchers.Default) {
            val fbState = feedback?.state?.value
            val records = fbState?.document?.records?.values.orEmpty()
            val likedAnimeKeys = records
                .filter { !it.target.isManga && it.target.episodeKey == null && it.reaction == Reaction.LIKE }
                .map { it.target.animeKey }
                .toSet()
            val dislikedAnimeKeys = records
                .filter { !it.target.isManga && it.target.episodeKey == null && it.reaction == Reaction.DISLIKE }
                .map { it.target.animeKey }
                .toSet()
            val likedMangaKeys = records
                .filter { it.target.isManga && it.reaction == Reaction.LIKE }
                .map { it.target.animeKey }
                .toSet()
            val dislikedMangaKeys = records
                .filter { it.target.isManga && it.reaction == Reaction.DISLIKE }
                .map { it.target.animeKey }
                .toSet()
            val likedAnimeIds = libraryAnime
                .filter { FeedbackTarget.anime(it.anime)?.animeKey in likedAnimeKeys }
                .map { it.id }
                .toSet()
            val dislikedAnimeIds = libraryAnime
                .filter { FeedbackTarget.anime(it.anime)?.animeKey in dislikedAnimeKeys }
                .map { it.id }
                .toSet()
            val likedMangaIds = libraryManga
                .filter { FeedbackTarget.manga(it.manga)?.animeKey in likedMangaKeys }
                .map { it.id }
                .toSet()
            val dislikedMangaIds = libraryManga
                .filter { FeedbackTarget.manga(it.manga)?.animeKey in dislikedMangaKeys }
                .map { it.id }
                .toSet()

            val combinedWeights = LinkedHashMap<String, Double>()
            if (libraryAnime.isNotEmpty() || animeHistory.isNotEmpty() || trackerSnapshot != null) {
                val taste = LocalAnimeRecommendationEngine().buildTasteProfile(
                    library = libraryAnime,
                    history = animeHistory,
                    localAnimeById = libraryAnime.associate { it.id to it.anime },
                    feedback = records,
                    remoteModels = fbState?.document?.remoteModels
                        ?.filterKeys { it != feedback.deviceId }
                        ?.values
                        .orEmpty(),
                    trackerAnimeEntries = trackerSnapshot?.animeEntries.orEmpty(),
                    yearByAnilistId = yearByAnilist,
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

            YakusokuWrappedCalculator.calculate(
                WrappedInput(
                    profileName = profileName,
                    libraryAnime = libraryAnime,
                    libraryManga = libraryManga,
                    animeHistory = animeHistory,
                    mangaHistory = mangaHistory,
                    genreWeights = combinedWeights,
                    trackerAnimeEntries = trackerSnapshot?.animeEntries.orEmpty(),
                    trackerMangaEntries = trackerSnapshot?.mangaEntries.orEmpty(),
                    animeYearByAnilistId = yearByAnilist,
                    animeFormatByAnilistId = formatByAnilist,
                    recordedAnimeWatchMsByAnimeId = recordedAnimeWatchMs,
                    recordedMangaReadMsByMangaId = recordedMangaReadMs,
                    recordedMangaReadMsTotal = totalMangaReadMs,
                    likedAnimeIds = likedAnimeIds,
                    dislikedAnimeIds = dislikedAnimeIds,
                    likedMangaIds = likedMangaIds,
                    dislikedMangaIds = dislikedMangaIds,
                ),
            )
        }
    }

    suspend fun loadTasteCardData(): TasteCardData = loadWrappedData().toTasteCardData()

    suspend fun renderWrappedBitmap(
        data: YakusokuWrappedData,
        style: WrappedCardStyle,
        palette: TasteCardPalette,
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = TasteCardData.CARD_WIDTH
        val h = TasteCardData.CARD_HEIGHT
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val contentTop = drawCardChrome(
            canvas = canvas,
            w = w,
            h = h,
            profileName = data.profileName,
            cardStyle = style,
            palette = palette,
        )

        when (style) {
            WrappedCardStyle.IDENTITY -> drawIdentitySlide(canvas, w, contentTop, data, palette)
            WrappedCardStyle.TASTE_DNA -> drawTasteDnaSlide(canvas, w, contentTop, data, palette)
            WrappedCardStyle.HALL_OF_FAME -> drawHallOfFameSlide(canvas, w, contentTop, data, palette)
        }

        bitmap
    }

    suspend fun renderBitmap(
        data: TasteCardData,
        palette: TasteCardPalette,
    ): Bitmap = renderWrappedBitmap(
        data = YakusokuWrappedData(
            profileName = data.profileName,
            animeCompleted = data.animeCompleted,
            episodesWatched = data.episodesWatched,
            animeWatchMinutes = data.episodesWatched * YakusokuWrappedCalculator.FALLBACK_MINUTES_PER_EPISODE,
            animeWatchMinutesEstimated = data.episodesWatched > 0,
            mangaCompleted = data.mangaCompleted,
            chaptersRead = data.chaptersRead,
            mangaReadMinutes = data.chaptersRead * YakusokuWrappedCalculator.FALLBACK_MINUTES_PER_CHAPTER,
            mangaReadMinutesEstimated = data.chaptersRead > 0,
            topGenres = data.topGenres,
            signatureTitles = data.signatureTitles,
        ),
        style = WrappedCardStyle.IDENTITY,
        palette = palette,
    )

    suspend fun shareWrappedCard(
        context: Context,
        data: YakusokuWrappedData,
        style: WrappedCardStyle,
        palette: TasteCardPalette,
    ) {
        val bitmap = renderWrappedBitmap(data, style, palette)
        val fileName = "yakusoku_wrapped_${style.fileKey}.png"
        val file = withContext(Dispatchers.IO) {
            val outFile = File(context.cacheDir, fileName)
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
        val chooser = Intent.createChooser(shareIntent, "Share Yakusoku Wrapped").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    suspend fun renderAndShare(
        context: Context,
        data: TasteCardData,
        palette: TasteCardPalette,
    ) {
        shareWrappedCard(
            context = context,
            data = YakusokuWrappedData(
                profileName = data.profileName,
                animeCompleted = data.animeCompleted,
                episodesWatched = data.episodesWatched,
                animeWatchMinutes = data.episodesWatched * YakusokuWrappedCalculator.FALLBACK_MINUTES_PER_EPISODE,
                animeWatchMinutesEstimated = data.episodesWatched > 0,
                mangaCompleted = data.mangaCompleted,
                chaptersRead = data.chaptersRead,
                mangaReadMinutes = data.chaptersRead * YakusokuWrappedCalculator.FALLBACK_MINUTES_PER_CHAPTER,
                mangaReadMinutesEstimated = data.chaptersRead > 0,
                topGenres = data.topGenres,
                signatureTitles = data.signatureTitles,
            ),
            style = WrappedCardStyle.IDENTITY,
            palette = palette,
        )
    }

    private fun drawCardChrome(
        canvas: Canvas,
        w: Int,
        h: Int,
        profileName: String?,
        cardStyle: WrappedCardStyle,
        palette: TasteCardPalette,
    ): Float {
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

        // Soft accent glows for editorial depth
        val topGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.accentArgb, if (palette.isDark) 44 else 28)
        }
        canvas.drawCircle(w * 0.88f, h * 0.08f, 340f, topGlowPaint)

        val bottomGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.accentArgb, if (palette.isDark) 20 else 14)
        }
        canvas.drawCircle(w * 0.14f, h * 0.90f, 260f, bottomGlowPaint)

        // Outer frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = palette.dividerArgb
        }
        canvas.drawRoundRect(RectF(36f, 36f, w - 36f, h - 36f), 40f, 40f, framePaint)

        var cursorY = 118f
        val wordmarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 44f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("YAKUSOKU", CARD_PADDING_X, cursorY, wordmarkPaint)

        val pillText = "WRAPPED"
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 22f
            letterSpacing = 0.10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pillTextWidth = pillTextPaint.measureText(pillText)
        val pillRect = RectF(
            w - CARD_PADDING_X - pillTextWidth - 48f,
            cursorY - 40f,
            w - CARD_PADDING_X,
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
        canvas.drawText(pillText, pillRect.left + 24f, pillRect.centerY() + 8f, pillTextPaint)

        if (!profileName.isNullOrBlank()) {
            cursorY += 52f
            val profilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textSecondaryArgb
                textSize = 29f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            canvas.drawText(
                ellipsize(profileName, profilePaint, w - CARD_PADDING_X * 2),
                CARD_PADDING_X,
                cursorY,
                profilePaint,
            )
        }

        cursorY += 42f
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.dividerArgb
            strokeWidth = 2f
        }
        canvas.drawLine(CARD_PADDING_X, cursorY, w - CARD_PADDING_X, cursorY, dividerPaint)

        // Slide indicator tag above footer
        val slideNum = cardStyle.ordinal + 1
        val slideTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 20f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            "$slideNum / 3 · ${cardStyle.title.uppercase(Locale.ENGLISH)}",
            w / 2f,
            h - 116f,
            slideTagPaint,
        )

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 22f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.04f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        canvas.drawText(TasteCardData.FOOTER_TEXT, w / 2f, h - 74f, footerPaint)

        return cursorY + 46f
    }

    private fun drawIdentitySlide(
        canvas: Canvas,
        w: Int,
        startY: Float,
        data: YakusokuWrappedData,
        palette: TasteCardPalette,
    ) {
        val contentW = w - CARD_PADDING_X * 2
        var y = startY + 20f

        val eyebrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 24f
            letterSpacing = 0.12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("YOUR WRAPPED PERSONA", CARD_PADDING_X, y, eyebrowPaint)
        y += 74f

        val personaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 62f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val personaLines = wrapLines(data.personaTitle, personaPaint, contentW, maxLines = 2)
        personaLines.forEachIndexed { idx, line ->
            canvas.drawText(line, CARD_PADDING_X, y + idx * 74f, personaPaint)
        }
        y += (personaLines.size - 1) * 74f + 64f

        // Two Hero Stat Blocks
        val gap = 24f
        val heroW = (contentW - gap) / 2f
        val heroH = 224f
        val tileBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.elevatedSurfaceArgb }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.dividerArgb
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 20f
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val heroValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 56f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val heroSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val leftRect = RectF(CARD_PADDING_X, y, CARD_PADDING_X + heroW, y + heroH)
        canvas.drawRoundRect(leftRect, 28f, 28f, tileBg)
        canvas.drawRoundRect(leftRect, 28f, 28f, stroke)
        canvas.drawText("MINUTES WATCHED", leftRect.left + 32f, leftRect.top + 52f, labelPaint)
        canvas.drawText(
            ellipsize(
                StatsCalculator.formatCount(data.animeWatchMinutes.toInt()),
                heroValPaint,
                heroW - 60f,
            ),
            leftRect.left + 32f,
            leftRect.top + 132f,
            heroValPaint,
        )
        val animeSub = "${
            YakusokuWrappedCalculator.formatMinutesSubtext(
                data.animeWatchMinutes,
                data.animeWatchMinutesEstimated,
            )
        } · ${StatsCalculator.formatCount(data.episodesWatched)} ep"
        canvas.drawText(
            ellipsize(animeSub, heroSubPaint, heroW - 60f),
            leftRect.left + 32f,
            leftRect.top + 182f,
            heroSubPaint,
        )

        val rightRect = RectF(CARD_PADDING_X + heroW + gap, y, w - CARD_PADDING_X, y + heroH)
        canvas.drawRoundRect(rightRect, 28f, 28f, tileBg)
        canvas.drawRoundRect(rightRect, 28f, 28f, stroke)
        canvas.drawText("CHAPTERS READ", rightRect.left + 32f, rightRect.top + 52f, labelPaint)
        canvas.drawText(
            ellipsize(StatsCalculator.formatCount(data.chaptersRead), heroValPaint, heroW - 60f),
            rightRect.left + 32f,
            rightRect.top + 132f,
            heroValPaint,
        )
        val mangaSub = "${
            YakusokuWrappedCalculator.formatMinutesSubtext(
                data.mangaReadMinutes,
                data.mangaReadMinutesEstimated,
            )
        } reading"
        canvas.drawText(
            ellipsize(mangaSub, heroSubPaint, heroW - 60f),
            rightRect.left + 32f,
            rightRect.top + 182f,
            heroSubPaint,
        )

        y += heroH + 62f

        // Anime vs Manga balance bar
        canvas.drawText("ANIME / MANGA BALANCE", CARD_PADDING_X, y, eyebrowPaint)
        y += 42f

        val balLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val balRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 28f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Anime ${data.animePercent}%", CARD_PADDING_X, y, balLeftPaint)
        canvas.drawText("Manga ${data.mangaPercent}%", w - CARD_PADDING_X, y, balRightPaint)

        y += 22f
        val barRect = RectF(CARD_PADDING_X, y, w - CARD_PADDING_X, y + 32f)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.textSecondaryArgb, if (palette.isDark) 95 else 85)
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accentArgb }
        canvas.drawRoundRect(barRect, 16f, 16f, trackPaint)
        if (data.animePercent > 0) {
            val fillW = (contentW * (data.animePercent / 100f)).coerceAtLeast(24f).coerceAtMost(contentW)
            canvas.drawRoundRect(
                RectF(barRect.left, barRect.top, barRect.left + fillW, barRect.bottom),
                16f,
                16f,
                accentPaint,
            )
        }

        y += 32f + 68f

        // 3 Bottom Badges
        val badgeGap = 18f
        val badgeW = (contentW - badgeGap * 2) / 3f
        val badgeH = 148f
        val badgeTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 18f
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val badgeValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val badgeSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        val eraVal = when {
            data.eraAffinity.isEmpty -> "—"
            data.eraAffinity.dominantEra != null -> data.eraAffinity.dominantEra.shortLabel
            else -> "Balanced"
        }
        val eraSub = when {
            data.eraAffinity.isEmpty -> "Add dates"
            data.eraAffinity.dominantEra != null -> "${data.eraAffinity.dominantPercent}% share"
            else -> "All eras"
        }
        val streakVal = "${data.longestStreakDays}d"
        val streakSub = if (data.currentStreakDays > 0) "Current ${data.currentStreakDays}d" else "No active run"

        val badges = listOf(
            Triple("DOMINANT ERA", eraVal, eraSub),
            Triple("PEAK RHYTHM", data.peakWindowLabel, "Most active"),
            Triple("BEST STREAK", streakVal, streakSub),
        )
        badges.forEachIndexed { idx, (title, value, sub) ->
            val left = CARD_PADDING_X + idx * (badgeW + badgeGap)
            val rect = RectF(left, y, left + badgeW, y + badgeH)
            canvas.drawRoundRect(rect, 24f, 24f, tileBg)
            canvas.drawRoundRect(rect, 24f, 24f, stroke)
            canvas.drawText(title, left + 22f, rect.top + 42f, badgeTitlePaint)
            canvas.drawText(ellipsize(value, badgeValPaint, badgeW - 44f), left + 22f, rect.top + 88f, badgeValPaint)
            canvas.drawText(ellipsize(sub, badgeSubPaint, badgeW - 44f), left + 22f, rect.top + 120f, badgeSubPaint)
        }
    }

    private fun drawTasteDnaSlide(
        canvas: Canvas,
        w: Int,
        startY: Float,
        data: YakusokuWrappedData,
        palette: TasteCardPalette,
    ) {
        val contentW = w - CARD_PADDING_X * 2
        var y = startY + 12f

        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 24f
            letterSpacing = 0.12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("TOP 5 GENRES", CARD_PADDING_X, y, sectionPaint)
        y += 38f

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
        }

        if (data.topGenres.isEmpty()) {
            canvas.drawText(
                "Start watching or reading to build your genre DNA.",
                CARD_PADDING_X,
                y + 30f,
                emptyTextPaint,
            )
            y += 140f
        } else {
            data.topGenres.take(5).forEach { (genre, fraction) ->
                val pct = (fraction.coerceIn(0f, 1f) * 100f).roundToInt()
                canvas.drawText(
                    ellipsize(genre, genreNamePaint, contentW - 100f),
                    CARD_PADDING_X,
                    y + 24f,
                    genreNamePaint,
                )
                canvas.drawText("$pct%", w - CARD_PADDING_X, y + 24f, genrePctPaint)
                val barTop = y + 38f
                canvas.drawRoundRect(
                    RectF(CARD_PADDING_X, barTop, w - CARD_PADDING_X, barTop + 18f),
                    9f,
                    9f,
                    trackPaint,
                )
                val fillW = contentW * fraction.coerceIn(0.04f, 1f)
                canvas.drawRoundRect(
                    RectF(CARD_PADDING_X, barTop, CARD_PADDING_X + fillW, barTop + 18f),
                    9f,
                    9f,
                    barPaint,
                )
                y += 74f
            }
        }

        y += 38f
        canvas.drawText("RELEASE ERA AFFINITY", CARD_PADDING_X, y, sectionPaint)
        val eraSummaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 22f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            ellipsize(data.eraAffinity.label, eraSummaryPaint, contentW * 0.56f),
            w - CARD_PADDING_X,
            y,
            eraSummaryPaint,
        )
        y += 28f

        val chartRect = RectF(CARD_PADDING_X, y, w - CARD_PADDING_X, y + 276f)
        val tileBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.elevatedSurfaceArgb }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.dividerArgb
        }
        canvas.drawRoundRect(chartRect, 28f, 28f, tileBg)
        canvas.drawRoundRect(chartRect, 28f, 28f, stroke)

        val buckets = EraBucket.entries
        val colW = (chartRect.width() - 80f) / buckets.size
        val maxBarH = 140f
        val barBaseY = chartRect.bottom - 56f
        val maxShare = data.eraAffinity.shares.values.maxOrNull()?.takeIf { it > 0f } ?: 1f

        val eraPctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 22f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val eraLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 22f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        buckets.forEachIndexed { idx, bucket ->
            val share = data.eraAffinity.shares[bucket] ?: 0f
            val pct = (share * 100f).roundToInt()
            val cx = chartRect.left + 40f + colW * idx + colW / 2f
            val bw = colW * 0.54f
            val fillH = if (share > 0f) ((share / maxShare) * maxBarH).coerceAtLeast(16f) else 10f

            val isDominant = data.eraAffinity.dominantEra == bucket ||
                (data.eraAffinity.dominantEra == null && share > 0f && share == maxShare)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when {
                    share <= 0f -> palette.dividerArgb
                    isDominant -> palette.accentArgb
                    else -> withAlpha(palette.accentArgb, if (palette.isDark) 130 else 110)
                }
            }
            val barRect = RectF(cx - bw / 2f, barBaseY - fillH, cx + bw / 2f, barBaseY)
            canvas.drawRoundRect(barRect, 14f, 14f, fillPaint)
            canvas.drawText("$pct%", cx, barRect.top - 14f, eraPctPaint)
            canvas.drawText(bucket.shortLabel, cx, chartRect.bottom - 20f, eraLblPaint)
        }

        y = chartRect.bottom + 54f
        canvas.drawText("FORMATS & COMPLETION", CARD_PADDING_X, y, sectionPaint)
        y += 28f

        val completionW = 248f
        val pillsAreaW = contentW - completionW - 24f
        val compRect = RectF(w - CARD_PADDING_X - completionW, y, w - CARD_PADDING_X, y + 140f)
        canvas.drawRoundRect(compRect, 24f, 24f, tileBg)
        canvas.drawRoundRect(compRect, 24f, 24f, stroke)

        val compValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 52f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val compLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 18f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("${data.completionRatePercent}%", compRect.centerX(), compRect.top + 74f, compValPaint)
        canvas.drawText("COMPLETION", compRect.centerX(), compRect.top + 112f, compLblPaint)

        // Format pills (2 rows max)
        val formats = if (data.preferredFormats.isEmpty()) listOf("Exploring") else data.preferredFormats.take(4)
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.accentArgb, if (palette.isDark) 40 else 26)
        }
        val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = withAlpha(palette.accentArgb, 120)
        }
        var px = CARD_PADDING_X
        var py = y + 6f
        formats.forEach { format ->
            val tw = pillTextPaint.measureText(format)
            val pw = (tw + 44f).coerceAtMost(pillsAreaW)
            if (px + pw > CARD_PADDING_X + pillsAreaW && px > CARD_PADDING_X) {
                px = CARD_PADDING_X
                py += 68f
            }
            if (py <= y + 84f) {
                val pRect = RectF(px, py, px + pw, py + 54f)
                canvas.drawRoundRect(pRect, 100f, 100f, pillBg)
                canvas.drawRoundRect(pRect, 100f, 100f, pillStroke)
                canvas.drawText(
                    ellipsize(format, pillTextPaint, pw - 36f),
                    pRect.left + 22f,
                    pRect.centerY() + 9f,
                    pillTextPaint,
                )
                px += pw + 14f
            }
        }
    }

    private fun drawHallOfFameSlide(
        canvas: Canvas,
        w: Int,
        startY: Float,
        data: YakusokuWrappedData,
        palette: TasteCardPalette,
    ) {
        val contentW = w - CARD_PADDING_X * 2
        var y = startY + 12f

        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 24f
            letterSpacing = 0.12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tileBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.elevatedSurfaceArgb }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.dividerArgb
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accentArgb }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onAccentArgb
            textSize = 26f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val emptyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 26f
        }

        canvas.drawText("TOP 5 SIGNATURE TITLES", CARD_PADDING_X, y, sectionPaint)
        y += 32f

        if (data.signatureTitles.isEmpty()) {
            canvas.drawText(
                "Your favorite anime and manga will appear here.",
                CARD_PADDING_X,
                y + 40f,
                emptyTextPaint,
            )
            y += 140f
        } else {
            data.signatureTitles.take(5).forEachIndexed { idx, title ->
                val rowRect = RectF(CARD_PADDING_X, y, w - CARD_PADDING_X, y + 82f)
                canvas.drawRoundRect(rowRect, 22f, 22f, tileBg)
                canvas.drawRoundRect(rowRect, 22f, 22f, stroke)
                val cx = CARD_PADDING_X + 46f
                val cy = rowRect.centerY()
                canvas.drawCircle(cx, cy, 24f, accentPaint)
                canvas.drawText("${idx + 1}", cx, cy + 9f, badgeTextPaint)
                canvas.drawText(
                    ellipsize(title, titleTextPaint, rowRect.width() - 116f),
                    CARD_PADDING_X + 90f,
                    cy + 10f,
                    titleTextPaint,
                )
                y += 98f
            }
        }

        y += 34f
        canvas.drawText("TOP CREATOR SPOTLIGHT", CARD_PADDING_X, y, sectionPaint)
        y += 26f

        val creatorRect = RectF(CARD_PADDING_X, y, w - CARD_PADDING_X, y + 122f)
        val accentBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.accentArgb, if (palette.isDark) 36 else 24)
        }
        val accentStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = withAlpha(palette.accentArgb, 130)
        }
        canvas.drawRoundRect(creatorRect, 26f, 26f, accentBg)
        canvas.drawRoundRect(creatorRect, 26f, 26f, accentStroke)

        val creatorLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentTextArgb
            textSize = 18f
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val creatorNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        if (data.topCreator != null) {
            canvas.drawText(
                "MOST RECURRING AUTHOR / ARTIST",
                creatorRect.left + 32f,
                creatorRect.top + 44f,
                creatorLabelPaint,
            )
            canvas.drawText(
                ellipsize(data.topCreator, creatorNamePaint, creatorRect.width() - 64f),
                creatorRect.left + 32f,
                creatorRect.top + 92f,
                creatorNamePaint,
            )
        } else {
            canvas.drawText("SPOTLIGHT", creatorRect.left + 32f, creatorRect.top + 44f, creatorLabelPaint)
            canvas.drawText(
                "Add more library entries to reveal a creator",
                creatorRect.left + 32f,
                creatorRect.top + 88f,
                emptyTextPaint,
            )
        }

        y = creatorRect.bottom + 36f

        val gap = 22f
        val tileW = (contentW - gap) / 2f
        val tileH = 140f
        val statValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimaryArgb
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val statLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondaryArgb
            textSize = 19f
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val leftStat = RectF(CARD_PADDING_X, y, CARD_PADDING_X + tileW, y + tileH)
        canvas.drawRoundRect(leftStat, 24f, 24f, tileBg)
        canvas.drawRoundRect(leftStat, 24f, 24f, stroke)
        canvas.drawText(
            TasteCardData.formatStatValue(data.animeCompleted),
            leftStat.left + 30f,
            leftStat.top + 72f,
            statValPaint,
        )
        canvas.drawText("ANIME COMPLETED", leftStat.left + 30f, leftStat.top + 110f, statLblPaint)

        val rightStat = RectF(CARD_PADDING_X + tileW + gap, y, w - CARD_PADDING_X, y + tileH)
        canvas.drawRoundRect(rightStat, 24f, 24f, tileBg)
        canvas.drawRoundRect(rightStat, 24f, 24f, stroke)
        canvas.drawText(
            TasteCardData.formatStatValue(data.mangaCompleted),
            rightStat.left + 30f,
            rightStat.top + 72f,
            statValPaint,
        )
        canvas.drawText("MANGA COMPLETED", rightStat.left + 30f, rightStat.top + 110f, statLblPaint)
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

    private fun wrapLines(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                if (lines.size == maxLines - 1) {
                    val remainingIdx = words.indexOf(word)
                    val rest = words.drop(remainingIdx).joinToString(" ")
                    lines.add(ellipsize(rest, paint, maxWidth))
                    return lines
                }
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines.take(maxLines)
    }
}
