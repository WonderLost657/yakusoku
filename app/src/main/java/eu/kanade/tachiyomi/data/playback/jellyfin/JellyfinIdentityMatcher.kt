package eu.kanade.tachiyomi.data.playback.jellyfin

import eu.kanade.tachiyomi.data.playback.PlaybackAmbiguityException
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import kotlin.math.abs

object JellyfinIdentityMatcher {

    private val POST_ID_REGEX = Regex("""\d+$""")
    private val NON_ALPHANUMERIC = Regex("""[^a-z0-9 ]""")
    private val MULTI_SPACE = Regex("""\s+""")
    private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")

    fun extractAniDbId(url: String): String? {
        val trimmed = url.trimEnd('/')
        // Never treat streaming provider URLs (such as AnimeKai) as AniDB IDs
        if (trimmed.contains("/watch/") || trimmed.contains("animekai") || trimmed.contains("#")) return null
        val clean = trimmed.substringBefore("#")
        return POST_ID_REGEX.find(clean)?.value
    }

    fun normalizeTitle(title: String): String {
        return NON_ALPHANUMERIC.replace(title.lowercase(), " ")
            .replace(MULTI_SPACE, " ")
            .trim()
    }

    fun extractYear(anime: Anime): Int? {
        val titleYear = YEAR_REGEX.find(anime.title)?.value?.toIntOrNull()
        if (titleYear != null) return titleYear

        val desc = anime.description.orEmpty()
        return YEAR_REGEX.find(desc)?.value?.toIntOrNull()
    }

    /**
     * Match an anime against candidate Jellyfin items with strict guardrails:
     * 1. Priority 1: Exact AniDB ID in item.ProviderIds
     * 2. Priority 2: Confirmed manual mapping (AniDB ID or Anime URL to Jellyfin Item ID)
     * 3. Priority 3: High-confidence heuristic match (normalized title equality, year diff <= 1)
     * Rejects ambiguous or mismatched candidates.
     */
    fun matchAnime(
        anime: Anime,
        candidates: List<JellyfinItemDto>,
        manualMappings: Map<String, String> = emptyMap(),
    ): JellyfinItemDto? {
        if (candidates.isEmpty()) return null

        val anidbId = extractAniDbId(anime.url)

        // 1. Priority 1: Exact AniDB ID match in ProviderIds
        if (anidbId != null) {
            val exactProvider = candidates.firstOrNull { item ->
                val pIds = item.providerIds ?: return@firstOrNull false
                pIds.entries.any { (k, v) ->
                    k.equals("AniDB", ignoreCase = true) && v.trim() == anidbId
                }
            }
            if (exactProvider != null) return exactProvider
        }

        // 2. Priority 2: User manual mapping
        if (manualMappings.isNotEmpty()) {
            val mappedItemId = (anidbId?.let { manualMappings[it] } ?: manualMappings[anime.url])
            if (mappedItemId != null) {
                val manualMatch = candidates.firstOrNull { it.id == mappedItemId }
                if (manualMatch != null) return manualMatch
            }
        }

        // 3. Priority 3: High-confidence heuristic match
        val normAnimeTitle = normalizeTitle(anime.title)
        val animeYear = extractYear(anime)

        // Check exact title matches first
        val exactTitleMatches = candidates.filter { item ->
            val normItemTitle = normalizeTitle(item.name)
            if (normAnimeTitle != normItemTitle) return@filter false
            if (animeYear != null && item.productionYear != null && abs(animeYear - item.productionYear) > 1) {
                return@filter false
            }
            true
        }

        if (exactTitleMatches.size == 1) {
            return exactTitleMatches.first()
        }
        if (exactTitleMatches.size > 1) {
            throw PlaybackAmbiguityException(
                "Multiple Jellyfin series match \"${anime.title}\": ${exactTitleMatches.joinToString {
                    it.name
                }}. Please set a manual mapping.",
                candidateTitles = exactTitleMatches.map { it.name },
            )
        }

        // Check close prefix matches (length diff <= 4)
        val closeMatches = candidates.filter { item ->
            val normItemTitle = normalizeTitle(item.name)
            val titlesClose =
                (normItemTitle.startsWith(normAnimeTitle) && normItemTitle.length <= normAnimeTitle.length + 4) ||
                    (normAnimeTitle.startsWith(normItemTitle) && normAnimeTitle.length <= normItemTitle.length + 4)
            if (!titlesClose) return@filter false
            if (animeYear != null && item.productionYear != null && abs(animeYear - item.productionYear) > 1) {
                return@filter false
            }
            true
        }

        if (closeMatches.size > 1) {
            throw PlaybackAmbiguityException(
                "Ambiguous candidates found for \"${anime.title}\": ${closeMatches.joinToString {
                    it.name
                }}. Please set a manual mapping.",
                candidateTitles = closeMatches.map { it.name },
            )
        }

        return closeMatches.firstOrNull()
    }

    /**
     * Match an episode against a list of Jellyfin episode items.
     * Supports fractional/decimal episode numbers and season disambiguation.
     */
    fun matchEpisode(
        episode: Episode,
        episodes: List<JellyfinItemDto>,
        seasonNumber: Double? = null,
    ): JellyfinItemDto? {
        if (episodes.isEmpty()) return null

        val targetEpNumber = episode.episodeNumber

        val matchingEpNumber = episodes.filter { item ->
            val idx = item.indexNumber?.toDouble() ?: return@filter false
            abs(idx - targetEpNumber) < 0.001
        }

        if (matchingEpNumber.isEmpty()) return null

        if (matchingEpNumber.size == 1) {
            return matchingEpNumber.first()
        }

        // Disambiguate multi-season series by ParentIndexNumber
        if (seasonNumber != null && seasonNumber > 0) {
            val seasonMatch = matchingEpNumber.firstOrNull { item ->
                val parentIdx = item.parentIndexNumber?.toDouble() ?: return@firstOrNull false
                abs(parentIdx - seasonNumber) < 0.001
            }
            if (seasonMatch != null) return seasonMatch
        }

        return matchingEpNumber.firstOrNull { it.parentIndexNumber == 1 } ?: matchingEpNumber.first()
    }
}
