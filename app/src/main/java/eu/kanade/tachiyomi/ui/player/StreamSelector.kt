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

package eu.kanade.tachiyomi.ui.player

import eu.kanade.tachiyomi.animesource.model.Video
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/**
 * Language bucket used by the pre-playback stream selector.
 *
 * These buckets are derived only from the labels the extension already provides
 * (video title and hoster name). Nothing is inferred from the stream itself.
 */
@Serializable
enum class StreamGroup {
    EnglishDub,
    JapaneseSub,
    OtherLanguage,
    Unclassified,
}

/** Language the user prefers to be highlighted first. */
enum class StreamLanguage {
    EnglishDub,
    JapaneseSub,
    OtherLanguage,
}

/** High-level audio language preference configured in Personalization. */
enum class PreferredAudioLanguage {
    NO_PREFERENCE,
    SUB,
    DUB,
}

/** Quality the user prefers to be highlighted first. */
enum class StreamQuality(val height: Int?) {
    P1080(1080),
    P720(720),
    P480(480),
    Any(null),
}

/** A hoster and the variants it resolved to. */
data class HosterVariants(
    val hosterIndex: Int,
    val hosterName: String,
    val videos: List<Video>,
)

/** One selectable variant, bound back to its position in the quality menu. */
data class StreamVariant(
    val hosterIndex: Int,
    val videoIndex: Int,
    val hosterName: String,
    val video: Video,
    val group: StreamGroup,
    val resolutionHeight: Int?,
)

/**
 * Stable identity of a variant the user confirmed, kept so the same stream can
 * be found again after the episode is reopened.
 *
 * Only metadata the extension already exposes is stored. URLs, headers, tokens
 * and cookies are deliberately never persisted.
 */
@Serializable
data class StreamSelectionIdentity(
    val episodeId: Long,
    val sourceId: Long,
    val hosterName: String,
    val hosterIndex: Int,
    val videoTitle: String,
    val resolutionHeight: Int?,
    val group: StreamGroup,
    val savedAt: Long = 0L,
)

/** Everything the selector UI needs for one episode. */
data class StreamSelectorState(
    val variants: List<StreamVariant>,
    val selectedIndex: Int,
    val recommendedIndex: Int,
    val preferredAudioLanguage: PreferredAudioLanguage = PreferredAudioLanguage.NO_PREFERENCE,
)

/** What the selector is currently showing. */
sealed interface StreamSelectorUiState {
    data object Resolving : StreamSelectorUiState
    data class Ready(val state: StreamSelectorState) : StreamSelectorUiState
    data class Failed(val message: String?) : StreamSelectorUiState
}

/**
 * Pure classification, ordering and best-pick logic for the stream selector.
 *
 * Kept free of Android and Compose types so it can be unit tested directly.
 */
object StreamSelector {

    private val resolutionPattern = Regex("(?i)(\\d{3,4})\\s*p")

    private val otherLanguageTokens = listOf(
        "spanish", "latino", "castellano", "espanol", "español",
        "portuguese", "portugues", "português", "brazil", "brasil", "dublado", "legendado",
        "french", "francais", "français", "vostfr",
        "german", "deutsch",
        "italian", "italiano",
        "arabic", "hindi", "tamil", "telugu", "malayalam", "bengali", "urdu",
        "russian", "korean", "chinese", "mandarin", "cantonese", "indonesian", "thai",
        "vietnamese", "tagalog", "filipino", "turkish", "polish", "dutch", "swedish",
        "danish", "norwegian", "finnish", "greek", "hebrew", "czech", "hungarian",
        "romanian", "ukrainian",
    )

    private val dubPattern = Regex("(?i)\\b(dub|dubbed|dubs|dubbing)\\b")
    private val engDubPattern = Regex("(?i)\\b(eng(lish)?\\s*dub(bed)?)\\b")
    private val dualAudioPattern = Regex("(?i)\\b(dual[- ]?audio)\\b")
    private val subPattern = Regex("(?i)\\b(sub|subs|subbed|subtitle|subtitles|hardsub|softsub)\\b")
    private val japanesePattern = Regex("(?i)\\b(japanese|jpn|jap|jp)\\b")

    private fun variantText(variant: StreamVariant): String =
        "${variant.video.videoTitle} ${variant.hosterName}".lowercase()

    private fun isDualAudio(variant: StreamVariant): Boolean =
        dualAudioPattern.containsMatchIn(variantText(variant))

    private fun isDubOnly(variant: StreamVariant): Boolean {
        if (variant.group == StreamGroup.OtherLanguage) return false
        val text = variantText(variant)
        if (isDualAudio(variant)) return false
        return variant.group == StreamGroup.EnglishDub ||
            engDubPattern.containsMatchIn(text) ||
            dubPattern.containsMatchIn(text)
    }

    /**
     * Lower rank means higher priority for [preferredAudioLanguage].
     * Non-matching streams are never hidden; they only sort behind matching ones.
     */
    fun audioPreferenceRank(
        variant: StreamVariant,
        preferredAudioLanguage: PreferredAudioLanguage,
    ): Int {
        val text = variantText(variant)
        val dualAudio = isDualAudio(variant)
        return when (preferredAudioLanguage) {
            PreferredAudioLanguage.NO_PREFERENCE -> 0
            PreferredAudioLanguage.SUB -> when {
                variant.group == StreamGroup.JapaneseSub -> 0
                variant.group == StreamGroup.OtherLanguage -> 2
                isDubOnly(variant) -> 3
                !dualAudio && (subPattern.containsMatchIn(text) || japanesePattern.containsMatchIn(text)) -> 0
                // Non-dub / unclassified / dual-audio variants still beat dub-only streams.
                else -> 1
            }
            PreferredAudioLanguage.DUB -> when {
                variant.group == StreamGroup.EnglishDub -> 0
                variant.group == StreamGroup.OtherLanguage -> 3
                dualAudio || engDubPattern.containsMatchIn(text) || dubPattern.containsMatchIn(text) -> 0
                variant.group == StreamGroup.Unclassified -> 1
                else -> 2
            }
        }
    }

    fun classify(hosterName: String, video: Video): StreamGroup {
        val text = "${video.videoTitle} $hosterName".lowercase()

        // An explicit non-English language wins, so "Portuguese Dub" is not
        // reported as an English dub.
        if (otherLanguageTokens.any { text.contains(it) }) {
            return StreamGroup.OtherLanguage
        }

        // A Japanese dub is not an English dub.
        if (japanesePattern.containsMatchIn(text) && dubPattern.containsMatchIn(text)) {
            return StreamGroup.OtherLanguage
        }

        if (dubPattern.containsMatchIn(text)) {
            return StreamGroup.EnglishDub
        }

        if (subPattern.containsMatchIn(text) || japanesePattern.containsMatchIn(text)) {
            return StreamGroup.JapaneseSub
        }

        return StreamGroup.Unclassified
    }

    fun resolutionHeight(video: Video): Int? {
        video.resolution?.let { return it }
        return resolutionPattern.find(video.videoTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun groupPriority(
        group: StreamGroup,
        preferredAudioLanguage: PreferredAudioLanguage = PreferredAudioLanguage.NO_PREFERENCE,
    ): Int = when (preferredAudioLanguage) {
        PreferredAudioLanguage.SUB -> when (group) {
            StreamGroup.JapaneseSub -> 0
            StreamGroup.Unclassified -> 1
            StreamGroup.OtherLanguage -> 2
            StreamGroup.EnglishDub -> 3
        }
        PreferredAudioLanguage.DUB,
        PreferredAudioLanguage.NO_PREFERENCE,
        -> when (group) {
            StreamGroup.EnglishDub -> 0
            StreamGroup.JapaneseSub -> 1
            StreamGroup.OtherLanguage -> 2
            StreamGroup.Unclassified -> 3
        }
    }

    fun buildVariants(
        hosters: List<HosterVariants>,
        preferredAudioLanguage: PreferredAudioLanguage = PreferredAudioLanguage.NO_PREFERENCE,
    ): List<StreamVariant> {
        val comparator = if (preferredAudioLanguage == PreferredAudioLanguage.NO_PREFERENCE) {
            compareBy<StreamVariant> { groupPriority(it.group) }
                .thenByDescending { it.resolutionHeight ?: -1 }
        } else {
            compareBy<StreamVariant> { audioPreferenceRank(it, preferredAudioLanguage) }
                .thenBy { groupPriority(it.group, preferredAudioLanguage) }
                .thenByDescending { it.resolutionHeight ?: -1 }
        }
        return hosters
            .flatMap { hoster ->
                hoster.videos.mapIndexed { videoIndex, video ->
                    StreamVariant(
                        hosterIndex = hoster.hosterIndex,
                        videoIndex = videoIndex,
                        hosterName = hoster.hosterName,
                        video = video,
                        group = classify(hoster.hosterName, video),
                        resolutionHeight = resolutionHeight(video),
                    )
                }
            }
            .sortedWith(comparator)
    }

    /**
     * Returns the index of the variant to highlight by default.
     *
     * When [preferredAudioLanguage] is [PreferredAudioLanguage.SUB] or [PreferredAudioLanguage.DUB],
     * matching streams are ranked ahead of non-matching streams before applying quality selection.
     * When [PreferredAudioLanguage.NO_PREFERENCE], existing language/quality selection is unchanged.
     */
    fun pickBest(
        variants: List<StreamVariant>,
        language: StreamLanguage,
        quality: StreamQuality,
        preferredAudioLanguage: PreferredAudioLanguage = PreferredAudioLanguage.NO_PREFERENCE,
    ): Int {
        if (variants.isEmpty()) return -1

        val candidates = if (preferredAudioLanguage == PreferredAudioLanguage.NO_PREFERENCE) {
            val preferredGroup = when (language) {
                StreamLanguage.EnglishDub -> StreamGroup.EnglishDub
                StreamLanguage.JapaneseSub -> StreamGroup.JapaneseSub
                StreamLanguage.OtherLanguage -> StreamGroup.OtherLanguage
            }
            variants.withIndex()
                .filter { it.value.group == preferredGroup }
                .ifEmpty { variants.withIndex().toList() }
        } else {
            val bestRank = variants.minOf { audioPreferenceRank(it, preferredAudioLanguage) }
            variants.withIndex()
                .filter { audioPreferenceRank(it.value, preferredAudioLanguage) == bestRank }
        }

        val targetHeight = quality.height ?: return candidates.first().index

        candidates.firstOrNull { it.value.resolutionHeight == targetHeight }?.let { return it.index }

        val atLeastTarget = candidates.filter { (it.value.resolutionHeight ?: -1) >= targetHeight }
        if (atLeastTarget.isNotEmpty()) {
            return atLeastTarget.minByOrNull { it.value.resolutionHeight ?: Int.MAX_VALUE }!!.index
        }

        return candidates.maxByOrNull { it.value.resolutionHeight ?: -1 }!!.index
    }

    private fun fingerprint(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    fun identityOf(variant: StreamVariant, episodeId: Long, sourceId: Long): StreamSelectionIdentity =
        identityOf(variant.hosterName, variant.hosterIndex, variant.video, episodeId, sourceId)

    fun identityOf(
        hosterName: String,
        hosterIndex: Int,
        video: Video,
        episodeId: Long,
        sourceId: Long,
    ): StreamSelectionIdentity =
        StreamSelectionIdentity(
            episodeId = episodeId,
            sourceId = sourceId,
            hosterName = fingerprint(hosterName),
            hosterIndex = hosterIndex,
            videoTitle = fingerprint(video.videoTitle),
            resolutionHeight = resolutionHeight(video),
            group = classify(hosterName, video),
        )

    /**
     * Finds the variant that matches a remembered selection in a freshly
     * resolved variant list.
     *
     * Require a unique match on server, title, language and resolution.
     * The selector handles missing or ambiguous matches.
     */
    fun matchRemembered(
        variants: List<StreamVariant>,
        identity: StreamSelectionIdentity,
    ): StreamVariant? {
        if (variants.isEmpty()) return null

        return variants.filter {
            it.hosterName.isNotBlank() &&
                it.video.videoTitle.isNotBlank() &&
                fingerprint(it.hosterName) == identity.hosterName &&
                it.group == identity.group &&
                it.resolutionHeight == identity.resolutionHeight &&
                fingerprint(it.video.videoTitle) == identity.videoTitle
        }.singleOrNull()
    }
}
