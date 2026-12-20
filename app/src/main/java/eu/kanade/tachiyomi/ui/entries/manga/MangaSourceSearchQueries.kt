package eu.kanade.tachiyomi.ui.entries.manga

import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import logcat.asLog
import logcat.logcat
import tachiyomi.domain.entries.manga.model.Manga

/**
 * Shared ordered search-query builder and multi-query cascade for matching
 * canonical AniList/library manga titles across scanlation source aliases.
 */
internal object MangaSourceSearchQueries {

    const val MAX_AUTO_QUERIES = 4
    const val HIGH_CONFIDENCE_STOP_SCORE = 60

    val STOPWORDS = setOf(
        "the", "of", "at", "in", "a", "an", "to", "for", "and", "my", "is", "s", "as", "was", "on", "by",
    )

    private val LATIN_LETTER_REGEX = Regex("""[A-Za-z]""")
    private val CLAUSE_PREPOSITION_REGEX = Regex("""\b(?:of|in|at|from)\s+(?:the\s+)?(.+)$""", RegexOption.IGNORE_CASE)
    private val SUBTITLE_SPLIT_REGEX = Regex("""\s*(?::|[\u2013\u2014]|\s-\s)\s*""")
    private val POSSESSIVE_REGEX = Regex("""['\u2019]s\b""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun isLatinScript(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return LATIN_LETTER_REGEX.containsMatchIn(trimmed) &&
            trimmed.none { it.isLetter() && it.code > 0x024F }
    }

    /**
     * Builds a deduplicated, ordered list of search queries capped at [maxQueries].
     * Order: primary title, English title, Romaji title, Latin-script synonyms,
     * and a distinctive-keyword fallback when the primary title has >= 4 words.
     */
    fun build(
        primaryTitle: String,
        englishTitle: String? = null,
        romajiTitle: String? = null,
        synonyms: List<String> = emptyList(),
        maxQueries: Int = MAX_AUTO_QUERIES,
    ): List<String> {
        val seenNorms = mutableSetOf<String>()
        val queries = mutableListOf<String>()

        fun addIfUnique(raw: String?) {
            val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return
            val norm = CanonicalMangaMatcher.normalizeTitle(cleaned)
            if (norm.isBlank() || !seenNorms.add(norm)) return
            queries.add(cleaned)
        }

        addIfUnique(primaryTitle)
        addIfUnique(englishTitle)
        addIfUnique(romajiTitle)
        synonyms.filter(::isLatinScript).forEach(::addIfUnique)

        if (queries.size < maxQueries) {
            buildSubtitlePrefix(primaryTitle)?.let(::addIfUnique)
        }
        if (queries.size < maxQueries) {
            buildKeywordFallback(primaryTitle)?.let(::addIfUnique)
        }

        return queries.take(maxQueries)
    }

    /**
     * Strips subtitles after colons or spaced dashes (e.g. "Solo Leveling: Ragnarok" -> "Solo Leveling").
     */
    fun buildSubtitlePrefix(title: String): String? {
        val parts = title.trim().split(SUBTITLE_SPLIT_REGEX, limit = 2)
        if (parts.size < 2) return null
        val prefix = parts[0].trim()
        return prefix.takeIf { it.length >= 4 && it.count(Char::isLetterOrDigit) >= 3 }
    }

    /**
     * Produces a 2–3 word distinctive-keyword fallback for long titles (>= 4 words),
     * stripping common stopwords (e.g., "Blink Master of the Magic Academy" -> "Magic Academy").
     */
    fun buildKeywordFallback(title: String): String? {
        val rawWords = title
            .replace(POSSESSIVE_REGEX, "")
            .trim()
            .split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }
        if (rawWords.size < 4) return null

        val clauseMatch = CLAUSE_PREPOSITION_REGEX.find(title.replace(POSSESSIVE_REGEX, ""))
        val clauseWords = clauseMatch?.groupValues?.get(1)
            ?.split(Regex("""[^\p{L}\p{N}]+"""))
            ?.filter { it.isNotBlank() && it.lowercase() !in STOPWORDS }
            .orEmpty()
        if (clauseWords.size in 2..3) {
            return clauseWords.joinToString(" ")
        }

        val contentWords = title
            .replace(POSSESSIVE_REGEX, "")
            .split(Regex("""[^\p{L}\p{N}]+"""))
            .filter { it.isNotBlank() && it.lowercase() !in STOPWORDS }
        if (contentWords.size < 2) return null

        val selected = if (contentWords.size >= 3) contentWords.take(3) else contentWords
        return selected.joinToString(" ")
    }

    /**
     * Searches [source] across [queries] (capped at [MAX_AUTO_QUERIES]), stopping immediately
     * when a high-confidence unambiguous match is found. Accumulates deduplicated candidates
     * keyed by URL so scoring evaluates the combined candidate pool and unmatched candidates
     * can be surfaced in a manual picker.
     */
    suspend fun searchWithCascade(
        source: CatalogueSource,
        queries: List<String>,
        target: Manga,
        verifiedAliases: List<String> = emptyList(),
        timeoutMs: Long? = null,
        shouldAbort: () -> Boolean = { false },
        executeSearch: (suspend (CatalogueSource, String) -> List<SManga>)? = null,
    ): MangaMatchOutcome {
        val capped = queries.take(MAX_AUTO_QUERIES)
        if (capped.isEmpty()) return MangaMatchOutcome.NotFound(emptyList())

        val block: suspend () -> MangaMatchOutcome = {
            val accumulated = LinkedHashMap<String, SManga>()
            var resolved: MangaMatchOutcome? = null
            for (query in capped) {
                if (shouldAbort()) {
                    resolved = MangaMatchOutcome.NotFound(accumulated.values.toList())
                    break
                }
                val results = try {
                    if (executeSearch != null) {
                        executeSearch(source, query)
                    } else {
                        source.getSearchManga(1, query, source.getFilterList()).mangas
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: LinkageError) {
                    logcat("MangaSourceSearchQueries", LogPriority.ERROR) {
                        "Extension linkage error on ${source.name} (${source.id})\n${e.asLog()}"
                    }
                    resolved = CanonicalMangaMatcher.matchProviderOutcome(
                        target = target,
                        candidates = accumulated.values.toList(),
                        verifiedAliases = verifiedAliases,
                    )
                    break
                } catch (e: Exception) {
                    if (isRateLimitOrBlockError(e)) {
                        resolved = CanonicalMangaMatcher.matchProviderOutcome(
                            target = target,
                            candidates = accumulated.values.toList(),
                            verifiedAliases = verifiedAliases,
                        )
                        break
                    }
                    emptyList()
                }
                for (candidate in results) {
                    if (candidate.url.isNotBlank() && candidate.title.isNotBlank()) {
                        accumulated.putIfAbsent(candidate.url, candidate)
                    }
                }
                if (shouldAbort()) {
                    resolved = MangaMatchOutcome.NotFound(accumulated.values.toList())
                    break
                }
                if (accumulated.isNotEmpty()) {
                    val outcome = CanonicalMangaMatcher.matchProviderOutcome(
                        target = target,
                        candidates = accumulated.values.toList(),
                        verifiedAliases = verifiedAliases,
                    )
                    if (outcome is MangaMatchOutcome.Matched && outcome.score >= HIGH_CONFIDENCE_STOP_SCORE) {
                        resolved = outcome
                        break
                    }
                }
            }
            resolved ?: CanonicalMangaMatcher.matchProviderOutcome(
                target = target,
                candidates = accumulated.values.toList(),
                verifiedAliases = verifiedAliases,
            )
        }

        return if (timeoutMs != null) {
            withTimeoutOrNull(timeoutMs) { block() } ?: MangaMatchOutcome.NotFound(emptyList())
        } else {
            block()
        }
    }

    internal fun isRateLimitOrBlockError(error: Throwable): Boolean {
        if (error is HttpException && error.code in setOf(403, 429, 503)) return true
        val className = error::class.java.simpleName
        val message = error.message.orEmpty()
        return className.contains("Cloudflare", ignoreCase = true) ||
            message.contains("cloudflare", ignoreCase = true) ||
            message.contains("HTTP error 403", ignoreCase = true) ||
            message.contains("HTTP error 429", ignoreCase = true) ||
            message.contains("HTTP error 503", ignoreCase = true)
    }
}
