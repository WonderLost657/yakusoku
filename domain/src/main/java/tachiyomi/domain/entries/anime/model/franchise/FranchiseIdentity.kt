package tachiyomi.domain.entries.anime.model.franchise

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchingHelper
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId

/** Identity checks shared by canonical navigation and provider layout resolution. */
object FranchiseIdentity {
    fun isUndatedAnnouncement(node: FranchiseNode): Boolean =
        (node.status == SAnime.UPCOMING || node.status == SAnime.UNKNOWN) &&
            (node.episodes ?: 0) <= 0 && node.seasonYear == null && node.startDate?.year == null

    fun selectableSeasons(graph: FranchiseGraph): List<FranchiseNode> =
        graph.canonSeasons.distinctBy { it.anilistId }.filterNot(::isUndatedAnnouncement)

    fun selectableRelatedMedia(graph: FranchiseGraph): List<FranchiseNode> =
        graph.relatedMedia.distinctBy { it.anilistId }.filterNot(::isUndatedAnnouncement)

    fun requireSeason(graph: FranchiseGraph, currentAnilistId: Int, targetAnilistId: Int): FranchiseNode {
        require(graph.containsAnilistId(currentAnilistId)) { "Active anime is outside the canonical franchise" }
        require(graph.integrity != GraphIntegrity.CONFLICTED && graph.integrity != GraphIntegrity.CYCLIC) { "Franchise identity is unresolved" }
        return selectableSeasons(graph).firstOrNull { it.anilistId == targetAnilistId }
            ?: selectableRelatedMedia(graph).firstOrNull { it.anilistId == targetAnilistId }
            ?: error("Selected installment is not a selectable member of the active canonical franchise")
    }


    private val RELEASE_DECORATION_REGEX = Regex(
        """(?i)(?:\s*[\(\[](?:sub|dub|softsub|dual\s+audio|raw|uncensored|tv)[\)\]]|\s*\((?:19|20)\d{2}\)|\s+\b(?:sub|dub|softsub|raw)\b$)"""
    )

    fun stripReleaseDecorations(title: String): String {
        var result = title
        while (RELEASE_DECORATION_REGEX.containsMatchIn(result)) {
            result = result.replace(RELEASE_DECORATION_REGEX, " ")
        }
        return result.trim()
    }

    fun matchesTitle(title: String, aliases: List<String>): Boolean {
        val normalized = normalize(title)
        return normalized.isNotBlank() && aliases.any { normalize(it) == normalized }
    }

    fun sameFranchiseTitle(title: String, aliases: List<String>): Boolean {
        fun root(value: String) = normalize(value).replace(
            Regex("""\s+(?:seasons?\s+\d+|part\s+\d+|cour\s+\d+).*$"""), "",
        ).trim().removeSuffix(" complete series").removeSuffix(" complete")
        val candidate = root(title)
        return candidate.isNotBlank() && aliases.any { root(it) == candidate }
    }

    private fun normalize(title: String): String {
        val roman = mapOf("ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9, "x" to 10)
        val stripped = stripReleaseDecorations(title)
        return AnilistMatchingHelper.normalizeTitle(stripped)
            .replace(Regex("""\b(\d+)(?:st|nd|rd|th) season\b"""), "season $1")
            .replace(Regex("""\b(ii|iii|iv|v|vi|vii|viii|ix|x)$""")) { "season ${roman[it.value]}" }
            .trim()
    }

    fun matchProvider(candidates: List<SAnime>, targetAnilistId: Int?, aliases: List<String>): SAnime? =
        candidates.distinctBy { it.url }.filter { candidate ->
            candidate.url.isNotBlank() &&
                (candidate.getAnilistId() == null || candidate.getAnilistId() == targetAnilistId) &&
                matchesTitle(candidate.title, aliases)
        }.singleOrNull()

    suspend fun resolveSeason(
        graph: FranchiseGraph,
        currentAnilistId: Int,
        targetAnilistId: Int,
        source: AnimeHttpSource,
    ): SAnime {
        val target = requireSeason(graph, currentAnilistId, targetAnilistId)
        val results = source.getSearchAnime(1, target.title, source.getFilterList()).animes
        currentCoroutineContext().ensureActive()
        fun aliases(node: FranchiseNode) = listOfNotNull(node.title, node.englishTitle, node.romajiTitle, node.nativeTitle) + node.synonyms
        val targetAliases = aliases(target)
        val uniqueAliases = targetAliases.filter { title ->
            graph.canonSeasons.none { other -> other.anilistId != targetAnilistId &&
                aliases(other).any { normalize(it) == normalize(title) } }
        }
        val candidates = results.filter { candidate ->
            matchesTitle(candidate.title, if (candidate.getAnilistId() == targetAnilistId) targetAliases else uniqueAliases)
        }
        return matchProvider(candidates, targetAnilistId, targetAliases)
            ?: error("No unambiguous provider identity for AniList $targetAnilistId; season unchanged")
    }
}
