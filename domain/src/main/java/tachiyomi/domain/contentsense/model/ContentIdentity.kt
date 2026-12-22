package tachiyomi.domain.contentsense.model

import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchResult
import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchingHelper
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import kotlinx.serialization.Serializable
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.getKitsuId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.ytie.model.YtieContentRef
import kotlin.math.abs

@Serializable
enum class SeasonAdaptationType {
    TV,
    TV_SHORT,
    MOVIE,
    SPECIAL,
    OVA,
    ONA,
    MUSIC,
    SEQUEL,
    PREQUEL,
    SIDE_STORY,
    SPIN_OFF,
    ADAPTATION,
    ALTERNATIVE,
    REMAKE,
    RECAP,
    UNKNOWN,
}

@Serializable
enum class IdentityMatchConfidence {
    CONFIRMED_ID,
    VERIFIED_CROSS_REF,
    HIGH_CONFIDENCE_TITLE,
    UNCERTAIN_AMBIGUOUS,
    UNRESOLVED,
}

@Serializable
data class CanonicalAnimeIdentity(
    val canonicalAnimeKey: String,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val kitsuId: Long? = null,
    val anidbId: Long? = null,
    val tvdbId: Int? = null,
    val imdbId: String? = null,
    val localAnimeId: Long? = null,
    val sourceId: Long? = null,
    val providerAnimeKey: String? = null,
    val franchiseRoot: String? = null,
    val seasonAdaptationType: SeasonAdaptationType = SeasonAdaptationType.UNKNOWN,
    val seasonOrdinal: Int? = null,
    val matchConfidence: IdentityMatchConfidence = IdentityMatchConfidence.UNRESOLVED,
    val matchReason: String? = null,
    val isUncertain: Boolean = false,
    val updatedAtUtcMs: Long = 0L,
    val schemaVersion: Int = 1,
)

@Serializable
data class CanonicalEpisodeIdentity(
    val episodeKey: String,
    val canonicalAnimeKey: String,
    val localEpisodeId: Long? = null,
    val episodeNumber: Double = -1.0,
    val isSpecial: Boolean = false,
    val seasonNumber: Int? = null,
    val anidbEid: Int? = null,
    val kitsuEpisodeId: String? = null,
)

@Serializable
data class FranchiseRelationSummary(
    val sourceAnimeKey: String,
    val targetAnimeKey: String,
    val targetAnilistId: Int? = null,
    val targetTitle: String,
    val relationType: String,
    val targetFormat: String? = null,
    val targetSeasonYear: Int? = null,
    val targetEpisodeCount: Int? = null,
)

sealed interface IdentityResolutionResult {
    data class Confirmed(val identity: CanonicalAnimeIdentity) : IdentityResolutionResult
    data class Uncertain(
        val fallbackIdentity: CanonicalAnimeIdentity,
        val candidateAnilistIds: List<Int>,
        val candidateTitles: List<String>,
        val reason: String,
    ) : IdentityResolutionResult
    data class Unresolved(
        val fallbackIdentity: CanonicalAnimeIdentity,
        val reason: String,
    ) : IdentityResolutionResult
}

object ContentIdentityResolver {

    private val REMAKE_OR_ALT_REGEX = Regex("""(?i)\b(remake|brotherhood|reboot|alternative|20\d{2}|19\d{2})\b""")
    private val SPECIAL_FORMAT_REGEX =
        Regex("""(?i)\b(ova|oad|ona|special|movie|film|gekijouban|recap|summary|digest)\b""")

    fun resolveLocalAnimeIdentity(
        anime: Anime,
        nowUtcMs: Long = System.currentTimeMillis(),
    ): CanonicalAnimeIdentity {
        val anilistId = anime.getAnilistId()
        val kitsuId = runCatching { anime.getKitsuId() }.getOrNull()
        val anidbId = anime.memo["anidb.id"]?.toString()?.trim('"')?.toLongOrNull()
            ?: anime.memo["anidb_id"]?.toString()?.trim('"')?.toLongOrNull()
        val malId = anime.memo["mal.id"]?.toString()?.trim('"')?.toIntOrNull()
            ?: anime.memo["myanimelist.id"]?.toString()?.trim('"')?.toIntOrNull()
        val canonicalKey = YtieContentRef.animeKey(
            anilistId = anilistId,
            sourceId = anime.source,
            animeUrl = anime.url,
            localAnimeId = anime.id,
        ) ?: "local_anime:${anime.id}"
        val providerKey = YtieContentRef.animeKey(
            anilistId = null,
            sourceId = anime.source,
            animeUrl = anime.url,
            localAnimeId = anime.id,
        )
        val seasonOrd = AnilistMatchingHelper.extractSeasonOrdinal(anime.title)
            ?: anime.seasonNumber.takeIf { it > 0.0 }?.toInt()
        val confidence = when {
            anilistId != null -> IdentityMatchConfidence.CONFIRMED_ID
            kitsuId != null || anidbId != null || malId != null -> IdentityMatchConfidence.VERIFIED_CROSS_REF
            else -> IdentityMatchConfidence.UNRESOLVED
        }
        return CanonicalAnimeIdentity(
            canonicalAnimeKey = canonicalKey,
            anilistId = anilistId,
            malId = malId,
            kitsuId = kitsuId,
            anidbId = anidbId,
            localAnimeId = anime.id,
            sourceId = anime.source,
            providerAnimeKey = providerKey,
            franchiseRoot = extractFranchiseRoot(anime.title),
            seasonAdaptationType = inferAdaptationType(anime.title, null),
            seasonOrdinal = seasonOrd,
            matchConfidence = confidence,
            matchReason = if (anilistId != null) "memo_anilist_id" else "local_provider_key",
            isUncertain = false,
            updatedAtUtcMs = nowUtcMs,
        )
    }

    fun resolveEpisodeIdentity(
        anime: Anime,
        episode: Episode,
        canonicalAnimeKey: String,
    ): CanonicalEpisodeIdentity {
        val epKey = YtieContentRef.episodeKey(
            sourceId = anime.source,
            animeUrl = anime.url,
            episodeUrl = episode.url,
            localEpisodeId = episode.id,
        ) ?: "local_episode:${episode.id}"
        val isSpecial = episode.name.contains("special", ignoreCase = true) ||
            episode.name.contains("ova", ignoreCase = true) ||
            episode.episodeNumber < 0.0
        val kitsuEpId = episode.memo["kitsu_episode_id"]?.toString()?.trim('"')
        val seasonNum = episode.memo["season_number"]?.toString()?.trim('"')?.toIntOrNull()
        return CanonicalEpisodeIdentity(
            episodeKey = epKey,
            canonicalAnimeKey = canonicalAnimeKey,
            localEpisodeId = episode.id,
            episodeNumber = episode.episodeNumber,
            isSpecial = isSpecial,
            seasonNumber = seasonNum,
            kitsuEpisodeId = kitsuEpId,
        )
    }

    /**
     * Resolves an [Anime] against AniList candidates while strictly preventing merges across
     * distinct seasons, sequels, remakes, movies, OVAs, or specials.
     */
    fun resolveWithAnilistCandidates(
        anime: Anime,
        candidates: List<AnilistMedia>,
        nowUtcMs: Long = System.currentTimeMillis(),
    ): IdentityResolutionResult {
        val base = resolveLocalAnimeIdentity(anime, nowUtcMs)
        if (base.anilistId != null) {
            val matched = candidates.firstOrNull { it.id == base.anilistId }
            return IdentityResolutionResult.Confirmed(
                base.copy(
                    malId = matched?.idMal ?: base.malId,
                    seasonAdaptationType = inferAdaptationType(anime.title, matched?.format),
                    matchConfidence = IdentityMatchConfidence.CONFIRMED_ID,
                    matchReason = "confirmed_anilist_id",
                    isUncertain = false,
                ),
            )
        }

        if (candidates.isEmpty()) {
            return IdentityResolutionResult.Unresolved(base, "no_candidates")
        }

        val compatible = candidates.filterNot { candidate ->
            areDistinctInstallments(
                sourceTitle = anime.title,
                targetTitles = candidate.allTitles(),
                targetFormat = candidate.format,
                targetSeasonYear = candidate.seasonYear,
            )
        }
        if (compatible.isEmpty()) {
            return IdentityResolutionResult.Uncertain(
                fallbackIdentity = base.copy(
                    matchConfidence = IdentityMatchConfidence.UNCERTAIN_AMBIGUOUS,
                    matchReason = "all_candidates_rejected_as_distinct_seasons_or_formats",
                    isUncertain = true,
                ),
                candidateAnilistIds = candidates.map { it.id },
                candidateTitles = candidates.map { it.preferredTitle },
                reason = "distinct_season_or_format_guard",
            )
        }

        // Check normalized season-ordinal equivalence (e.g. "Season 2" == "2nd Season" == "II")
        val normSrc = normalizeWithSeasonOrdinal(anime.title)
        val ordinalExact = compatible.filter { c ->
            c.allTitles().any { normalizeWithSeasonOrdinal(it) == normSrc }
        }
        if (ordinalExact.size == 1) {
            val m = ordinalExact.single()
            val confirmedKey = YtieContentRef.animeKey(m.id, anime.source, anime.url, anime.id)
                ?: base.canonicalAnimeKey
            return IdentityResolutionResult.Confirmed(
                base.copy(
                    canonicalAnimeKey = confirmedKey,
                    anilistId = m.id,
                    malId = m.idMal ?: base.malId,
                    seasonAdaptationType = inferAdaptationType(m.preferredTitle, m.format),
                    seasonOrdinal = AnilistMatchingHelper.extractSeasonOrdinal(m.preferredTitle) ?: base.seasonOrdinal,
                    matchConfidence = IdentityMatchConfidence.HIGH_CONFIDENCE_TITLE,
                    matchReason = "normalized_season_ordinal_exact_match",
                    isUncertain = false,
                    updatedAtUtcMs = nowUtcMs,
                ),
            )
        }

        return when (val res = AnilistMatchingHelper.findBestMatch(anime.title, compatible)) {
            is AnilistMatchResult.ExactMatch -> {
                val m = res.media
                val confirmedKey = YtieContentRef.animeKey(m.id, anime.source, anime.url, anime.id)
                    ?: base.canonicalAnimeKey
                IdentityResolutionResult.Confirmed(
                    base.copy(
                        canonicalAnimeKey = confirmedKey,
                        anilistId = m.id,
                        malId = m.idMal ?: base.malId,
                        seasonAdaptationType = inferAdaptationType(m.preferredTitle, m.format),
                        seasonOrdinal =
                        AnilistMatchingHelper.extractSeasonOrdinal(m.preferredTitle) ?: base.seasonOrdinal,
                        matchConfidence = IdentityMatchConfidence.HIGH_CONFIDENCE_TITLE,
                        matchReason = "unambiguous_title_and_installment_match",
                        isUncertain = false,
                        updatedAtUtcMs = nowUtcMs,
                    ),
                )
            }
            is AnilistMatchResult.Ambiguous -> {
                IdentityResolutionResult.Uncertain(
                    fallbackIdentity = base.copy(
                        matchConfidence = IdentityMatchConfidence.UNCERTAIN_AMBIGUOUS,
                        matchReason = "ambiguous_candidates:${res.candidates.size}",
                        isUncertain = true,
                    ),
                    candidateAnilistIds = res.candidates.map { it.id },
                    candidateTitles = res.candidates.map { it.preferredTitle },
                    reason = "ambiguous_title_or_adaptation",
                )
            }
            is AnilistMatchResult.NoMatch -> {
                IdentityResolutionResult.Unresolved(base, "below_confidence_threshold")
            }
        }
    }

    /**
     * Guards against incorrectly merging distinct anime seasons, movies, OVAs, or remakes.
     */
    fun areDistinctInstallments(
        sourceTitle: String,
        targetTitles: List<String>,
        targetFormat: String? = null,
        targetSeasonYear: Int? = null,
    ): Boolean {
        val srcOrd = AnilistMatchingHelper.extractSeasonOrdinal(sourceTitle)
        val tgtOrds = targetTitles.mapNotNull { AnilistMatchingHelper.extractSeasonOrdinal(it) }
        if (srcOrd != null && tgtOrds.isNotEmpty() && srcOrd !in tgtOrds) {
            return true
        }
        if (srcOrd == null && tgtOrds.any { it > 1 }) {
            // Source has no season > 1 marker, target explicitly says Season 2/3/etc.
            return true
        }
        if (srcOrd != null && srcOrd > 1 && tgtOrds.isEmpty()) {
            // Source explicitly says Season 2+, target has no season ordinal (likely Season 1)
            return true
        }

        val srcFormat = AnilistMatchingHelper.inferQueryFormat(sourceTitle.lowercase())
        val tgtFormat = targetFormat?.uppercase()
        if (srcFormat != null && tgtFormat != null && srcFormat != tgtFormat) {
            if (!(srcFormat == "OVA" && (tgtFormat == "SPECIAL" || tgtFormat == "OVA"))) {
                return true
            }
        }
        if (srcFormat == null && tgtFormat in setOf("MOVIE", "OVA", "SPECIAL", "MUSIC")) {
            val srcHasSpecialKw = SPECIAL_FORMAT_REGEX.containsMatchIn(sourceTitle)
            if (!srcHasSpecialKw) return true
        }

        val srcYear = Regex("""\b((?:19|20)\d{2})\b""").find(sourceTitle)?.groupValues?.get(1)?.toIntOrNull()
        if (srcYear != null && targetSeasonYear != null && abs(srcYear - targetSeasonYear) >= 2) {
            return true
        }

        val srcRemake = REMAKE_OR_ALT_REGEX.find(sourceTitle)?.groupValues?.get(1)?.lowercase()
        val tgtRemake = targetTitles.firstNotNullOfOrNull {
            REMAKE_OR_ALT_REGEX.find(it)?.groupValues?.get(1)?.lowercase()
        }
        if (srcRemake != null && tgtRemake != null && srcRemake != tgtRemake) {
            return true
        }
        if ((srcRemake == "brotherhood" || srcRemake == "remake") && tgtRemake == null) {
            return true
        }
        if ((tgtRemake == "brotherhood" || tgtRemake == "remake") && srcRemake == null) {
            return true
        }

        return false
    }

    fun inferAdaptationType(title: String, format: String?): SeasonAdaptationType {
        val f = format?.uppercase()
        val lower = title.lowercase()
        return when {
            lower.contains("remake") || lower.contains("brotherhood") -> SeasonAdaptationType.REMAKE
            lower.contains("recap") || lower.contains("summary") -> SeasonAdaptationType.RECAP
            f == "MOVIE" || lower.contains("movie") || lower.contains("gekijouban") -> SeasonAdaptationType.MOVIE
            f == "OVA" || lower.contains(" ova") || lower.startsWith("ova") -> SeasonAdaptationType.OVA
            f == "ONA" -> SeasonAdaptationType.ONA
            f == "SPECIAL" || lower.contains("special") -> SeasonAdaptationType.SPECIAL
            f == "TV_SHORT" -> SeasonAdaptationType.TV_SHORT
            f == "MUSIC" -> SeasonAdaptationType.MUSIC
            f == "TV" -> SeasonAdaptationType.TV
            else -> SeasonAdaptationType.UNKNOWN
        }
    }

    fun extractFranchiseRoot(title: String): String {
        val stripped = FranchiseIdentity.stripReleaseDecorations(title).lowercase().trim()
        val root = stripped
            .split(":", " - ", " – ")
            .first()
            .replace(Regex("""(?i)\s+(?:season|part|cour|act)\s+\d+.*"""), "")
            .replace(Regex("""(?i)\s+(?:ii|iii|iv|v|vi|vii|viii|ix|x)$"""), "")
            .replace(Regex("""(?i)\s+(?:the\s+)?(?:movie|film|ova|special).*"""), "")
            .trim()
        return AnilistMatchingHelper.normalizeTitle(root.ifBlank { stripped })
    }

    private fun normalizeWithSeasonOrdinal(title: String): String {
        val roman = mapOf(
            "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9,
            "x" to 10,
        )
        val stripped = FranchiseIdentity.stripReleaseDecorations(title)
        return AnilistMatchingHelper.normalizeTitle(stripped)
            .replace(Regex("""\b(\d+)(?:st|nd|rd|th) season\b"""), "season $1")
            .replace(Regex("""\b(ii|iii|iv|v|vi|vii|viii|ix|x)\b""")) { "season ${roman[it.value]}" }
            .trim()
    }
}
