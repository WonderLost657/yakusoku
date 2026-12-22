package tachiyomi.domain.contentsense.service

import kotlinx.serialization.Serializable
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.ExtractionMethod
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.MetadataProvenance
import tachiyomi.domain.contentsense.model.SceneContentAnnotation
import tachiyomi.domain.contentsense.model.SceneType
import tachiyomi.domain.ytie.model.YtieContentRef

@Serializable
data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val styleOrSpeaker: String? = null,
)

@Serializable
data class UserSceneAnnotationInput(
    val startPositionMs: Long,
    val endPositionMs: Long,
    val sceneType: SceneType = SceneType.UNKNOWN,
    val featureIds: List<String> = emptyList(),
    val participatingCharacterIds: List<String> = emptyList(),
    val isSpoilerSensitive: Boolean = false,
    val label: String? = null,
)

/**
 * Ingests authorized, user-supplied scene annotations and timestamped subtitle cues
 * (.srt / .vtt / .ass) to produce Level-5 [SceneContentAnnotation] records.
 *
 * Privacy & compliance guarantees:
 * - Never downloads media or bypasses DRM/provider restrictions.
 * - Never persists raw full subtitle text; stores only derived features and timing.
 * - Unclassifiable intervals remain [SceneType.UNKNOWN] rather than fabricated.
 */
class SceneAnnotationIngestor(
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {

    fun ingestUserAnnotations(
        canonicalAnimeKey: String,
        episodeKey: String,
        referenceEditionKey: String,
        inputs: List<UserSceneAnnotationInput>,
        sourceId: String = "user_annotation",
        refreshedAtUtcMs: Long = nowUtcMs(),
    ): List<SceneContentAnnotation> {
        return inputs.mapIndexedNotNull { idx, input ->
            if (input.startPositionMs < 0L || input.endPositionMs <= input.startPositionMs) {
                return@mapIndexedNotNull null
            }
            val features = input.featureIds.mapNotNull { fid ->
                val tax = ContentTaxonomyRegistry.getById(fid) ?: return@mapNotNull null
                ContentFeatureObservation(
                    featureId = tax.id,
                    dimension = tax.dimension,
                    relevance = 0.85f,
                    confidence = 0.90f,
                    presenceState = FeaturePresenceState.PRESENT,
                    provenance = MetadataProvenance(
                        sourceId = sourceId,
                        originKind = MetadataOriginKind.USER_ANNOTATION,
                        extractionMethod = ExtractionMethod.MANUAL_USER_ANNOTATION,
                        lastRefreshedUtcMs = refreshedAtUtcMs,
                        applicableLevel = ContentLevel.SCENE,
                        evidenceRef = "user_scene:$idx:${input.startPositionMs}-${input.endPositionMs}",
                    ),
                    isSpoilerSensitive = input.isSpoilerSensitive || tax.isSpoilerSensitive,
                )
            }
            val sceneId = "scene:${YtieContentRef.sha256(
                "$episodeKey|$referenceEditionKey|${input.startPositionMs}|${input.endPositionMs}",
            ).take(20)}"
            SceneContentAnnotation(
                sceneId = sceneId,
                canonicalAnimeKey = canonicalAnimeKey,
                episodeKey = episodeKey,
                referenceEditionKey = referenceEditionKey,
                startPositionMs = input.startPositionMs,
                endPositionMs = input.endPositionMs,
                sceneType = input.sceneType,
                participatingCharacterIds = input.participatingCharacterIds.distinct(),
                features = features,
                timestampAlignmentConfidence = 1.0f,
                annotationConfidence = 0.90f,
                originKind = MetadataOriginKind.USER_ANNOTATION,
                evidenceRef = input.label ?: "user_annotation:$idx",
                isSpoilerSensitive = input.isSpoilerSensitive,
                refreshedAtUtcMs = refreshedAtUtcMs,
            )
        }
    }

    /**
     * Parses SRT or WebVTT cues into memory, segments them into scene windows, and derives
     * neutral scene features without storing raw subtitle text.
     */
    fun parseSubtitlesToScenes(
        canonicalAnimeKey: String,
        episodeKey: String,
        referenceEditionKey: String,
        subtitleContent: String,
        formatHint: String = "srt",
        sourceId: String = "authorized_subtitle",
        windowMs: Long = DEFAULT_SCENE_WINDOW_MS,
        refreshedAtUtcMs: Long = nowUtcMs(),
    ): List<SceneContentAnnotation> {
        val cues = when (formatHint.lowercase()) {
            "vtt", "webvtt" -> parseSrtOrVttCues(subtitleContent)
            "ass", "ssa" -> parseAssCues(subtitleContent)
            else -> parseSrtOrVttCues(subtitleContent)
        }
        if (cues.isEmpty()) return emptyList()

        // Group cues into contiguous windows separated by >= 8s silence or capped at windowMs
        val windows = mutableListOf<MutableList<SubtitleCue>>()
        var current = mutableListOf<SubtitleCue>()
        for (cue in cues.sortedBy { it.startMs }) {
            if (cue.endMs <= cue.startMs) continue
            if (current.isEmpty()) {
                current.add(cue)
            } else {
                val gap = cue.startMs - current.last().endMs
                val span = cue.endMs - current.first().startMs
                if (gap >= 8_000L || span > windowMs) {
                    windows.add(current)
                    current = mutableListOf(cue)
                } else {
                    current.add(cue)
                }
            }
        }
        if (current.isNotEmpty()) windows.add(current)

        return windows.mapIndexed { idx, group ->
            val startMs = group.first().startMs
            val endMs = group.last().endMs
            val combinedText = group.joinToString(" ") { it.text }.lowercase()
            val styles = group.mapNotNull { it.styleOrSpeaker?.lowercase() }

            val (sceneType, derivedFeatures, confidence) = classifyDialogueWindow(
                textLower = combinedText,
                styles = styles,
                cueCount = group.size,
                durationMs = (endMs - startMs).coerceAtLeast(1L),
                sourceId = sourceId,
                evidenceRef = "sub_win:$idx:$startMs-$endMs",
                refreshedAtUtcMs = refreshedAtUtcMs,
            )

            val sceneId = "scene:${YtieContentRef.sha256("$episodeKey|$referenceEditionKey|$startMs|$endMs").take(20)}"
            SceneContentAnnotation(
                sceneId = sceneId,
                canonicalAnimeKey = canonicalAnimeKey,
                episodeKey = episodeKey,
                referenceEditionKey = referenceEditionKey,
                startPositionMs = startMs,
                endPositionMs = endMs,
                sceneType = sceneType,
                dialogueDerivedFeatures = derivedFeatures,
                features = derivedFeatures,
                timestampAlignmentConfidence = 1.0f,
                annotationConfidence = confidence,
                originKind = MetadataOriginKind.DETERMINISTIC_EXTRACTED,
                evidenceRef = "subtitle_window:$idx:${group.size}_cues",
                isSpoilerSensitive = false,
                refreshedAtUtcMs = refreshedAtUtcMs,
            )
        }
    }

    private fun classifyDialogueWindow(
        textLower: String,
        styles: List<String>,
        cueCount: Int,
        durationMs: Long,
        sourceId: String,
        evidenceRef: String,
        refreshedAtUtcMs: Long,
    ): Triple<SceneType, List<ContentFeatureObservation>, Float> {
        val isOpEd =
            styles.any {
                it.contains("op") ||
                    it.contains("opening") ||
                    it.contains("ed") ||
                    it.contains("ending") ||
                    it.contains("lyric")
            } ||
                textLower.contains("previously on") ||
                textLower.contains("next episode preview")
        if (isOpEd) {
            return Triple(
                SceneType.OPENING_ENDING_RECAP,
                listOfNotNull(obs("scene.opening_ending_recap", 0.90f, 0.80f, sourceId, evidenceRef, refreshedAtUtcMs)),
                0.80f,
            )
        }

        val cuesPerMin = (cueCount.toDouble() / (durationMs / 60_000.0).coerceAtLeast(0.1))
        val hits = mutableListOf<Pair<SceneType, String>>()

        if (NEGOTIATION_WORDS.count { textLower.contains(it) } >= 2) {
            hits.add(SceneType.NEGOTIATION to "scene.negotiation")
        }
        if (CONFRONTATION_WORDS.count { textLower.contains(it) } >= 2) {
            hits.add(SceneType.PSYCHOLOGICAL_CONFRONTATION to "scene.psychological_confrontation")
        }
        if (RECONCILIATION_WORDS.count { textLower.contains(it) } >= 2) {
            hits.add(SceneType.EMOTIONAL_RECONCILIATION to "scene.emotional_reconciliation")
        }
        if (COMEDY_WORDS.count { textLower.contains(it) } >= 2) {
            hits.add(SceneType.COMEDIC_SEQUENCE to "scene.comedic_sequence")
        }
        if (ACTION_WORDS.count { textLower.contains(it) } >= 2) {
            hits.add(SceneType.ACTION_SEQUENCE to "scene.action_sequence")
        }
        if (hits.isEmpty() && cuesPerMin >= 16.0 && cueCount >= 6) {
            hits.add(SceneType.EXPOSITION to "scene.exposition")
        }

        if (hits.isEmpty()) {
            // Prefer explicit UNKNOWN over fabricating a scene classification
            return Triple(SceneType.UNKNOWN, emptyList(), 0.25f)
        }

        val primaryType = hits.first().first
        val features = hits.mapNotNull { (_, fid) ->
            obs(
                fid,
                relevance = 0.62f,
                confidence = 0.55f,
                sourceId = sourceId,
                evidenceRef = evidenceRef,
                refreshedAtUtcMs = refreshedAtUtcMs,
            )
        }
        return Triple(primaryType, features, 0.55f)
    }

    private fun obs(
        featureId: String,
        relevance: Float,
        confidence: Float,
        sourceId: String,
        evidenceRef: String,
        refreshedAtUtcMs: Long,
    ): ContentFeatureObservation? {
        val tax = ContentTaxonomyRegistry.getById(featureId) ?: return null
        return ContentFeatureObservation(
            featureId = tax.id,
            dimension = tax.dimension,
            relevance = relevance,
            confidence = confidence,
            presenceState = FeaturePresenceState.PRESENT,
            provenance = MetadataProvenance(
                sourceId = sourceId,
                originKind = MetadataOriginKind.DETERMINISTIC_EXTRACTED,
                extractionMethod = ExtractionMethod.SUBTITLE_CUE_HEURISTIC,
                lastRefreshedUtcMs = refreshedAtUtcMs,
                applicableLevel = ContentLevel.SCENE,
                evidenceRef = evidenceRef,
            ),
            isSpoilerSensitive = tax.isSpoilerSensitive,
        )
    }

    fun parseSrtOrVttCues(raw: String): List<SubtitleCue> {
        val blocks = raw.replace("\r\n", "\n").split(Regex("""\n{2,}"""))
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val timingLineIdx = lines.indexOfFirst { it.contains("-->") }
            if (timingLineIdx < 0) continue
            val timingMatch = TIMECODE_REGEX.find(lines[timingLineIdx]) ?: continue
            val startMs = parseTimecodeToMs(timingMatch.groupValues[1]) ?: continue
            val endMs = parseTimecodeToMs(timingMatch.groupValues[2]) ?: continue
            val text = lines.drop(timingLineIdx + 1)
                .joinToString(" ")
                .replace(Regex("""<[^>]+>|\{[^}]+\}"""), "")
                .trim()
            if (text.isNotBlank() && endMs > startMs) {
                cues.add(SubtitleCue(startMs, endMs, text))
            }
        }
        return cues
    }

    fun parseAssCues(raw: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        for (line in raw.replace("\r\n", "\n").lines()) {
            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val parts = line.substringAfter(":").split(",", limit = 10)
            if (parts.size < 10) continue
            val startMs = parseAssTimeToMs(parts[1].trim()) ?: continue
            val endMs = parseAssTimeToMs(parts[2].trim()) ?: continue
            val style = parts[3].trim()
            val text = parts[9].replace(Regex("""\{[^}]+\}|\\N|\\n"""), " ").trim()
            if (text.isNotBlank() && endMs > startMs) {
                cues.add(SubtitleCue(startMs, endMs, text, styleOrSpeaker = style))
            }
        }
        return cues
    }

    private fun parseTimecodeToMs(tc: String): Long? {
        val parts = tc.trim().replace(',', '.').split(":")
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val sMs = (parts[2].toDoubleOrNull() ?: return null) * 1000.0
                (h * 3_600_000L) + (m * 60_000L) + sMs.toLong()
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val sMs = (parts[1].toDoubleOrNull() ?: return null) * 1000.0
                (m * 60_000L) + sMs.toLong()
            }
            else -> null
        }
    }

    private fun parseAssTimeToMs(tc: String): Long? {
        val parts = tc.split(":")
        if (parts.size != 3) return null
        val h = parts[0].toLongOrNull() ?: return null
        val m = parts[1].toLongOrNull() ?: return null
        val s = parts[2].toDoubleOrNull() ?: return null
        return (h * 3_600_000L) + (m * 60_000L) + (s * 1000.0).toLong()
    }

    companion object {
        const val DEFAULT_SCENE_WINDOW_MS = 90_000L
        private val TIMECODE_REGEX =
            Regex("""(\d{1,2}:?\d{2}:\d{2}[.,]\d{2,3})\s*-->\s*(\d{1,2}:?\d{2}:\d{2}[.,]\d{2,3})""")

        private val NEGOTIATION_WORDS =
            listOf("deal", "terms", "condition", "treaty", "offer", "bargain", "compromise", "alliance", "negotiate")
        private val CONFRONTATION_WORDS =
            listOf("bluff", "trap", "outsmart", "checkmate", "confess", "liar", "culprit", "see through")
        private val RECONCILIATION_WORDS =
            listOf("forgive", "sorry", "thank you", "apologize", "understand now", "missed you")
        private val COMEDY_WORDS = listOf("haha", "idiot", "seriously?!", "what the heck", "no way!", "kidding")
        private val ACTION_WORDS = listOf("attack", "dodge", "strike", "blade", "blast", "shield", "defend", "run!")
    }
}
