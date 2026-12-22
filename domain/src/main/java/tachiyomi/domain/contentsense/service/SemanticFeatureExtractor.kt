package tachiyomi.domain.contentsense.service

import kotlinx.serialization.Serializable
import tachiyomi.domain.contentsense.model.CharacterContentProfile
import tachiyomi.domain.contentsense.model.CharacterRole
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.ExtractionMethod
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.MetadataProvenance
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import kotlin.math.sqrt

@Serializable
data class RawStructuredTag(
    val name: String,
    val rank: Int? = null,
    val isMediaSpoiler: Boolean = false,
    val isGeneralSpoiler: Boolean = false,
)

data class TextPhraseRule(
    val featureId: String,
    val strongPhrases: List<String> = emptyList(),
    val weakKeywords: List<String> = emptyList(),
    val baseRelevance: Float = 0.65f,
    val baseConfidence: Float = 0.62f,
    val isSpoilerSensitive: Boolean = false,
)

/**
 * Deterministic, provenance-aware semantic feature extractor.
 *
 * - Maps structured provider genres and scored tags to the normalized taxonomy.
 * - Extracts narrative, character, storytelling, and setting traits from text with
 *   sentence-level negation detection, uncertainty/hedging attenuation, and single-mention gating.
 * - Produces L2-normalized sparse vectors for fast similarity retrieval.
 */
class SemanticFeatureExtractor(
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {

    fun extractFromStructuredGenres(
        genres: List<String>,
        sourceId: String,
        level: ContentLevel = ContentLevel.ANIME,
        evidenceRef: String? = null,
        refreshedAtUtcMs: Long = nowUtcMs(),
    ): List<ContentFeatureObservation> {
        val out = mutableListOf<ContentFeatureObservation>()
        for (raw in genres) {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) continue
            val feature = ContentTaxonomyRegistry.resolveTag(trimmed) ?: continue
            out.add(
                ContentFeatureObservation(
                    featureId = feature.id,
                    dimension = feature.dimension,
                    relevance = 0.78f,
                    confidence = 0.92f,
                    presenceState = FeaturePresenceState.PRESENT,
                    provenance = MetadataProvenance(
                        sourceId = sourceId,
                        originKind = MetadataOriginKind.PROVIDER_STRUCTURED,
                        extractionMethod = ExtractionMethod.GENRE_DIRECT_MAP,
                        lastRefreshedUtcMs = refreshedAtUtcMs,
                        applicableLevel = level,
                        evidenceRef = evidenceRef ?: "genre:$trimmed",
                    ),
                    isSpoilerSensitive = feature.isSpoilerSensitive,
                ),
            )
        }
        return ContentFeatureObservation.consolidate(out)
    }

    fun extractFromStructuredTags(
        tags: List<RawStructuredTag>,
        sourceId: String,
        level: ContentLevel = ContentLevel.ANIME,
        evidenceRef: String? = null,
        refreshedAtUtcMs: Long = nowUtcMs(),
    ): List<ContentFeatureObservation> {
        val out = mutableListOf<ContentFeatureObservation>()
        for (tag in tags) {
            val feature = ContentTaxonomyRegistry.resolveTag(tag.name) ?: continue
            val rankNorm = tag.rank?.let { (it / 100f).coerceIn(0.15f, 1.0f) } ?: 0.65f
            val confidence = if (tag.rank != null) {
                (0.65f + 0.30f * (tag.rank / 100f)).coerceIn(0.60f, 0.95f)
            } else {
                0.80f
            }
            out.add(
                ContentFeatureObservation(
                    featureId = feature.id,
                    dimension = feature.dimension,
                    relevance = rankNorm,
                    confidence = confidence,
                    presenceState = FeaturePresenceState.PRESENT,
                    provenance = MetadataProvenance(
                        sourceId = sourceId,
                        originKind = MetadataOriginKind.PROVIDER_STRUCTURED,
                        extractionMethod = ExtractionMethod.STRUCTURED_TAG_MAP,
                        lastRefreshedUtcMs = refreshedAtUtcMs,
                        applicableLevel = level,
                        evidenceRef = evidenceRef ?: "tag:${tag.name}",
                        rawTagRank = tag.rank,
                    ),
                    isSpoilerSensitive = feature.isSpoilerSensitive || tag.isMediaSpoiler || tag.isGeneralSpoiler,
                ),
            )
        }
        return ContentFeatureObservation.consolidate(out)
    }

    /**
     * Extracts features from descriptive text while handling negation, hedging/uncertainty,
     * and single-mention gating (avoiding false positives from a lone passing word).
     */
    fun extractFromText(
        text: String?,
        sourceId: String,
        level: ContentLevel,
        evidenceRef: String? = null,
        refreshedAtUtcMs: Long = nowUtcMs(),
        allowSingleWeakKeyword: Boolean = false,
    ): List<ContentFeatureObservation> {
        if (text.isNullOrBlank()) return emptyList()
        val cleanText = stripHtmlTags(text)
        val sentences = SENTENCE_SPLIT_REGEX.split(cleanText)
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        if (sentences.isEmpty()) return emptyList()

        val observations = mutableListOf<ContentFeatureObservation>()

        for (rule in PHRASE_RULES) {
            val feature = ContentTaxonomyRegistry.getById(rule.featureId) ?: continue
            var positiveStrongHits = 0
            var positiveWeakHits = 0
            var hedgedHits = 0
            var negatedHits = 0

            for (sentence in sentences) {
                val strongMatch = rule.strongPhrases.firstOrNull { containsWholePhrase(sentence, it) }
                val weakMatches = rule.weakKeywords.count { containsWholePhrase(sentence, it) }
                if (strongMatch == null && weakMatches == 0) continue

                val matchedTerm = strongMatch ?: rule.weakKeywords.first { containsWholePhrase(sentence, it) }
                val negated = isNegatedNear(sentence, matchedTerm)
                val hedged = isHedged(sentence)

                if (negated) {
                    negatedHits++
                } else {
                    if (strongMatch != null) positiveStrongHits++
                    positiveWeakHits += weakMatches
                    if (hedged) {
                        hedgedHits += (if (strongMatch != null) 1 else 0) + weakMatches
                    }
                }
            }

            // Single-mention gating: require >=1 strong phrase OR >=2 weak keyword hits (unless explicitly relaxed)
            val qualifiesPositive = positiveStrongHits > 0 ||
                positiveWeakHits >= 2 ||
                (allowSingleWeakKeyword && positiveWeakHits >= 1)

            if (negatedHits > 0 && !qualifiesPositive) {
                observations.add(
                    ContentFeatureObservation(
                        featureId = feature.id,
                        dimension = feature.dimension,
                        relevance = 0.0f,
                        confidence = 0.65f,
                        presenceState = FeaturePresenceState.NEGATED_IN_TEXT,
                        provenance = MetadataProvenance(
                            sourceId = sourceId,
                            originKind = MetadataOriginKind.DETERMINISTIC_EXTRACTED,
                            extractionMethod = ExtractionMethod.PHRASE_PATTERN_RULE,
                            lastRefreshedUtcMs = refreshedAtUtcMs,
                            applicableLevel = level,
                            evidenceRef = evidenceRef,
                        ),
                        isSpoilerSensitive = rule.isSpoilerSensitive || feature.isSpoilerSensitive,
                    ),
                )
                continue
            }

            if (!qualifiesPositive) continue

            val strengthBoost = ((positiveStrongHits * 0.12f) + (positiveWeakHits * 0.05f)).coerceAtMost(0.25f)
            val relevance = (rule.baseRelevance + strengthBoost).coerceIn(0.25f, 0.95f)
            var confidence = (rule.baseConfidence + (positiveStrongHits * 0.08f)).coerceIn(0.35f, 0.85f)
            var presence = FeaturePresenceState.PRESENT

            if (hedgedHits > 0 && hedgedHits >= (positiveStrongHits + positiveWeakHits)) {
                confidence = (confidence * 0.65f).coerceIn(0.25f, 0.70f)
                presence = FeaturePresenceState.UNCERTAIN
            }
            if (negatedHits > 0) {
                confidence = (confidence * 0.70f).coerceIn(0.25f, 0.75f)
            }

            observations.add(
                ContentFeatureObservation(
                    featureId = feature.id,
                    dimension = feature.dimension,
                    relevance = relevance,
                    confidence = confidence,
                    presenceState = presence,
                    provenance = MetadataProvenance(
                        sourceId = sourceId,
                        originKind = MetadataOriginKind.DETERMINISTIC_EXTRACTED,
                        extractionMethod = ExtractionMethod.PHRASE_PATTERN_RULE,
                        lastRefreshedUtcMs = refreshedAtUtcMs,
                        applicableLevel = level,
                        evidenceRef = evidenceRef,
                    ),
                    isSpoilerSensitive = rule.isSpoilerSensitive || feature.isSpoilerSensitive,
                    hasContradiction = negatedHits > 0,
                ),
            )
        }

        return ContentFeatureObservation.consolidate(observations)
    }

    /**
     * Builds a Level-2 character profile distinguishing role, protagonist-only traits,
     * and verified vs inferred character attributes.
     */
    fun extractCharacterProfile(
        characterId: String,
        canonicalAnimeKey: String,
        name: String,
        alternativeNames: List<String>,
        rawRole: String?,
        description: String?,
        sourceId: String,
        refreshedAtUtcMs: Long = nowUtcMs(),
    ): CharacterContentProfile {
        val role = mapCharacterRole(rawRole, description)
        val rawTraits = extractFromText(
            text = description,
            sourceId = sourceId,
            level = ContentLevel.CHARACTER,
            evidenceRef = "character:$characterId",
            refreshedAtUtcMs = refreshedAtUtcMs,
            allowSingleWeakKeyword = false,
        ).filter { obs ->
            // Do not attach protagonist-specific traits to non-protagonist characters
            val isProtagonistTrait = obs.featureId in PROTAGONIST_ONLY_FEATURES
            !isProtagonistTrait || role == CharacterRole.PROTAGONIST || role == CharacterRole.MAIN
        }

        val archetypes = mutableListOf<String>()
        if (!description.isNullOrBlank()) {
            val lower = stripHtmlTags(description).lowercase()
            if (lower.contains("strategist") || lower.contains("tactician") || lower.contains("mastermind")) {
                archetypes.add("Tactician / Strategist")
            }
            if (lower.contains("leader") ||
                lower.contains("commander") ||
                lower.contains("captain") ||
                lower.contains("king")
            ) {
                archetypes.add("Leader")
            }
            if (lower.contains("mentor") || lower.contains("teacher") || lower.contains("sensei")) {
                archetypes.add("Mentor")
            }
            if (lower.contains("rival")) {
                archetypes.add("Rival")
            }
            if (lower.contains("prodigy") || lower.contains("genius")) {
                archetypes.add("Prodigy")
            }
        }

        val importance = when (role) {
            CharacterRole.PROTAGONIST -> 1.0f
            CharacterRole.MAIN -> 0.85f
            CharacterRole.ANTAGONIST -> 0.80f
            CharacterRole.SUPPORTING -> 0.55f
            CharacterRole.BACKGROUND -> 0.25f
            CharacterRole.UNKNOWN -> 0.30f
        }

        val confidence = when {
            rawRole != null && !description.isNullOrBlank() -> 0.85f
            rawRole != null -> 0.75f
            else -> 0.45f
        }

        return CharacterContentProfile(
            characterId = characterId,
            canonicalAnimeKey = canonicalAnimeKey,
            name = name,
            alternativeNames = alternativeNames.distinct(),
            role = role,
            archetypes = archetypes.distinct(),
            traits = rawTraits,
            importanceScore = importance,
            isSpoilerSensitive = rawTraits.any { it.isSpoilerSensitive },
            originKind = if (rawRole !=
                null
            ) {
                MetadataOriginKind.PROVIDER_STRUCTURED
            } else {
                MetadataOriginKind.DETERMINISTIC_EXTRACTED
            },
            confidence = confidence,
            refreshedAtUtcMs = refreshedAtUtcMs,
        )
    }

    /**
     * Builds an L2-normalized sparse feature vector for efficient similarity queries.
     * Excludes negated and unknown observations.
     */
    fun buildSparseVector(observations: List<ContentFeatureObservation>): Map<String, Float> {
        val raw = mutableMapOf<String, Double>()
        for (obs in observations) {
            if (obs.presenceState != FeaturePresenceState.PRESENT) continue
            val spec = ContentTaxonomyRegistry.getById(obs.featureId)?.specificity ?: 0.6f
            val weight = obs.relevance.toDouble() * obs.confidence.toDouble() * (0.5 + 0.5 * spec)
            if (weight > 0.0) {
                raw[obs.featureId] = maxOf(raw[obs.featureId] ?: 0.0, weight)
            }
        }
        if (raw.isEmpty()) return emptyMap()
        val norm = sqrt(raw.values.sumOf { it * it })
        if (norm <= 0.0) return emptyMap()
        return raw.mapValues { (_, v) -> (v / norm).toFloat() }
    }

    private fun mapCharacterRole(rawRole: String?, description: String?): CharacterRole {
        val roleUpper = rawRole?.trim()?.uppercase()
        val descLower = description?.lowercase().orEmpty()
        return when (roleUpper) {
            "MAIN" -> if (descLower.contains("protagonist") || descLower.contains("main character")) {
                CharacterRole.PROTAGONIST
            } else {
                CharacterRole.MAIN
            }
            "SUPPORTING" -> if (descLower.contains("antagonist") || descLower.contains("main villain")) {
                CharacterRole.ANTAGONIST
            } else {
                CharacterRole.SUPPORTING
            }
            "BACKGROUND" -> CharacterRole.BACKGROUND
            else -> CharacterRole.UNKNOWN
        }
    }

    private fun containsWholePhrase(sentence: String, phrase: String): Boolean {
        val idx = sentence.indexOf(phrase)
        if (idx < 0) return false
        val beforeOk = idx == 0 || !sentence[idx - 1].isLetterOrDigit()
        val end = idx + phrase.length
        val afterOk = end >= sentence.length || !sentence[end].isLetterOrDigit()
        return beforeOk && afterOk
    }

    private fun isNegatedNear(sentence: String, phrase: String): Boolean {
        val idx = sentence.indexOf(phrase)
        if (idx <= 0) return false
        val prefixWindow = sentence.substring((idx - 32).coerceAtLeast(0), idx)
        return NEGATION_MARKERS.any { marker ->
            val mIdx = prefixWindow.lastIndexOf(marker)
            mIdx >= 0 && (mIdx == 0 || !prefixWindow[mIdx - 1].isLetterOrDigit())
        }
    }

    private fun isHedged(sentence: String): Boolean {
        return HEDGING_MARKERS.any { containsWholePhrase(sentence, it) }
    }

    private fun stripHtmlTags(raw: String): String {
        return raw.replace(HTML_TAG_REGEX, " ")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    companion object {
        private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val SENTENCE_SPLIT_REGEX = Regex("""(?<=[.!?;])\s+|\n+""")

        private val NEGATION_MARKERS = listOf(
            "not ",
            "never ",
            "without ",
            "no ",
            "lacks ",
            "lacking ",
            "avoids ",
            "avoiding ",
            "unlike ",
            "hardly ",
            "isn't ",
            "doesn't ",
            "didn't ",
            "far from ",
        )

        private val HEDGING_MARKERS = listOf(
            "rumored",
            "seemingly",
            "might",
            "possibly",
            "appears to",
            "allegedly",
            "perhaps",
            "may be",
        )

        private val PROTAGONIST_ONLY_FEATURES = setOf(
            "char.intelligent_protagonist",
            "char.proactive_protagonist",
            "char.underdog",
            "char.overpowered_protagonist",
            "char.morally_ambiguous_protagonist",
            "story.single_protagonist_focus",
        )

        val PHRASE_RULES: List<TextPhraseRule> = listOf(
            TextPhraseRule(
                featureId = "theme.political_intrigue",
                strongPhrases = listOf(
                    "political intrigue",
                    "court intrigue",
                    "power struggle",
                    "geopolitical",
                    "political machinations",
                    "royal succession",
                ),
                weakKeywords = listOf(
                    "politics",
                    "diplomacy",
                    "faction",
                    "treaty",
                    "parliament",
                    "chancellor",
                    "noble",
                ),
                baseRelevance = 0.72f,
            ),
            TextPhraseRule(
                featureId = "theme.kingdom_building",
                strongPhrases = listOf(
                    "kingdom building",
                    "nation building",
                    "build a nation",
                    "govern the territory",
                    "establish a kingdom",
                ),
                weakKeywords = listOf("governance", "infrastructure", "territory", "subjects", "prosperity"),
                baseRelevance = 0.78f,
            ),
            TextPhraseRule(
                featureId = "theme.psychological_competition",
                strongPhrases = listOf(
                    "battle of wits",
                    "mind games",
                    "psychological game",
                    "death game",
                    "outwit his opponents",
                    "outwit her opponents",
                ),
                weakKeywords = listOf("gamble", "bluff", "psychological", "manipulation", "outsmart"),
                baseRelevance = 0.76f,
            ),
            TextPhraseRule(
                featureId = "theme.strategic_conflict",
                strongPhrases = listOf(
                    "military strategy",
                    "tactical warfare",
                    "battle of wits",
                    "strategic command",
                    "war tactics",
                ),
                weakKeywords = listOf("strategy", "tactical", "campaign", "battlefield", "commander", "maneuver"),
                baseRelevance = 0.70f,
            ),
            TextPhraseRule(
                featureId = "theme.power_progression",
                strongPhrases = listOf(
                    "grow stronger",
                    "training arc",
                    "level up",
                    "ascend the ranks",
                    "martial arts mastery",
                ),
                weakKeywords = listOf("strength", "training", "cultivation", "rank", "ability"),
                baseRelevance = 0.68f,
            ),
            TextPhraseRule(
                featureId = "theme.survival",
                strongPhrases = listOf("fight for survival", "struggle to survive", "kill or be killed", "stranded in"),
                weakKeywords = listOf("survive", "survival", "post-apocalyptic", "scavenge"),
                baseRelevance = 0.70f,
            ),
            TextPhraseRule(
                featureId = "theme.investigation",
                strongPhrases = listOf(
                    "solve the mystery",
                    "serial killer",
                    "criminal investigation",
                    "uncover the truth",
                    "detective agency",
                ),
                weakKeywords = listOf("detective", "clues", "murder", "case", "suspect", "investigate"),
                baseRelevance = 0.74f,
            ),
            TextPhraseRule(
                featureId = "theme.redemption",
                strongPhrases = listOf("seek redemption", "atone for", "second chance at life"),
                weakKeywords = listOf("redemption", "atonement", "regret", "forgiveness"),
                baseRelevance = 0.68f,
                isSpoilerSensitive = true,
            ),
            TextPhraseRule(
                featureId = "theme.betrayal",
                strongPhrases = listOf("betrayed by", "treachery", "double-cross"),
                weakKeywords = listOf("betrayal", "traitor", "deceived"),
                baseRelevance = 0.68f,
                isSpoilerSensitive = true,
            ),
            TextPhraseRule(
                featureId = "theme.leadership",
                strongPhrases = listOf("leads his allies", "leads her team", "take command", "assume leadership"),
                weakKeywords = listOf("leader", "captain", "commander", "unite"),
                baseRelevance = 0.66f,
            ),
            TextPhraseRule(
                featureId = "theme.time_manipulation",
                strongPhrases = listOf("time travel", "time loop", "travel back in time", "relive the past"),
                weakKeywords = listOf("timeline", "temporal", "rewind"),
                baseRelevance = 0.78f,
            ),
            TextPhraseRule(
                featureId = "theme.economics_trade",
                strongPhrases = listOf("merchant", "supply and demand", "trade route", "currency manipulation"),
                weakKeywords = listOf("commerce", "profit", "debt", "market", "gold coins"),
                baseRelevance = 0.76f,
            ),
            TextPhraseRule(
                featureId = "theme.existential_philosophy",
                strongPhrases = listOf(
                    "meaning of life",
                    "human nature",
                    "what it means to be human",
                    "fleeting nature",
                ),
                weakKeywords = listOf("philosophy", "mortality", "memory", "purpose", "existence"),
                baseRelevance = 0.72f,
            ),
            TextPhraseRule(
                featureId = "char.intelligent_protagonist",
                strongPhrases = listOf(
                    "genius strategist",
                    "brilliant mind",
                    "prodigy",
                    "sharp intellect",
                    "analytical mind",
                ),
                weakKeywords = listOf("genius", "clever", "intelligent", "brilliant", "deduction"),
                baseRelevance = 0.74f,
            ),
            TextPhraseRule(
                featureId = "char.strategic_mastermind",
                strongPhrases = listOf(
                    "mastermind",
                    "orchestrates",
                    "pulls the strings",
                    "grand scheme",
                    "ten steps ahead",
                ),
                weakKeywords = listOf("strategist", "tactician", "schemer", "manipulates"),
                baseRelevance = 0.80f,
            ),
            TextPhraseRule(
                featureId = "char.calculated_decision_making",
                strongPhrases = listOf(
                    "coldly rational",
                    "calculated decision",
                    "pragmatic approach",
                    "weighs every option",
                ),
                weakKeywords = listOf("calculated", "pragmatic", "methodical", "rational"),
                baseRelevance = 0.72f,
            ),
            TextPhraseRule(
                featureId = "char.proactive_protagonist",
                strongPhrases = listOf(
                    "takes matters into his own hands",
                    "takes matters into her own hands",
                    "relentlessly pursues",
                ),
                weakKeywords = listOf("ambitious", "proactive", "determined", "driven"),
                baseRelevance = 0.66f,
            ),
            TextPhraseRule(
                featureId = "char.underdog",
                strongPhrases = listOf(
                    "weakest hunter",
                    "bottom of the class",
                    "ridiculed for his lack",
                    "born without magic",
                ),
                weakKeywords = listOf("underdog", "powerless", "outcast", "mocked"),
                baseRelevance = 0.72f,
            ),
            TextPhraseRule(
                featureId = "char.overpowered_protagonist",
                strongPhrases = listOf(
                    "unrivaled power",
                    "defeats enemies with a single",
                    "overwhelming strength",
                    "strongest in the world",
                ),
                weakKeywords = listOf("overpowered", "invincible", "unbeatable"),
                baseRelevance = 0.74f,
            ),
            TextPhraseRule(
                featureId = "char.morally_ambiguous_protagonist",
                strongPhrases = listOf(
                    "morally grey",
                    "morally gray",
                    "anti-hero",
                    "stops at nothing",
                    "ruthless methods",
                ),
                weakKeywords = listOf("ruthless", "villain", "merciless", "cunning"),
                baseRelevance = 0.76f,
            ),
            TextPhraseRule(
                featureId = "char.competent_leader",
                strongPhrases = listOf("capable leader", "earned the loyalty", "charismatic commander"),
                weakKeywords = listOf("inspire", "command", "mentor", "unite"),
                baseRelevance = 0.70f,
            ),
            TextPhraseRule(
                featureId = "char.ensemble_driven",
                strongPhrases = listOf("ensemble cast", "intertwined fates", "diverse cast of"),
                weakKeywords = listOf("companions", "party members", "squad", "fellow"),
                baseRelevance = 0.64f,
            ),
            TextPhraseRule(
                featureId = "story.slow_burn",
                strongPhrases = listOf("slow burn", "gradually unfolds", "meditative pace", "quiet journey"),
                weakKeywords = listOf("gradual", "atmospheric", "reflective"),
                baseRelevance = 0.68f,
            ),
            TextPhraseRule(
                featureId = "story.dialogue_driven",
                strongPhrases = listOf("verbal sparring", "dialogue-driven", "witty banter", "battle of words"),
                weakKeywords = listOf("debate", "negotiate", "conversation", "argument"),
                baseRelevance = 0.70f,
            ),
            TextPhraseRule(
                featureId = "story.tactical_problem_solving",
                strongPhrases = listOf(
                    "tactical problem",
                    "clever countermeasure",
                    "clever countermeasures",
                    "exploit the weakness",
                    "ingenious plan",
                ),
                weakKeywords = listOf("tactic", "tactics", "strategy", "counter", "exploit", "analyze"),
                baseRelevance = 0.72f,
            ),
            TextPhraseRule(
                featureId = "story.long_term_planning",
                strongPhrases = listOf("years in the making", "long-term plan", "long game", "carefully laid plan"),
                weakKeywords = listOf("preparation", "scheme", "foundation"),
                baseRelevance = 0.75f,
            ),
            TextPhraseRule(
                featureId = "setting.medieval_fantasy",
                strongPhrases = listOf("sword and magic", "medieval kingdom", "demon king", "adventurer guild"),
                weakKeywords = listOf("kingdom", "knight", "magic", "dungeon", "guild", "empire"),
                baseRelevance = 0.66f,
            ),
            TextPhraseRule(
                featureId = "setting.school",
                strongPhrases = listOf("high school", "elite academy", "magic academy", "student council"),
                weakKeywords = listOf("school", "academy", "classroom", "campus", "students"),
                baseRelevance = 0.68f,
            ),
            TextPhraseRule(
                featureId = "setting.political_institution",
                strongPhrases = listOf(
                    "imperial court",
                    "royal palace",
                    "student council",
                    "inner court",
                    "noble house",
                ),
                weakKeywords = listOf("emperor", "senate", "council", "minister", "throne"),
                baseRelevance = 0.72f,
            ),
            TextPhraseRule(
                featureId = "setting.military_organization",
                strongPhrases = listOf("armed forces", "special task force", "military academy", "survey corps"),
                weakKeywords = listOf("military", "regiment", "army", "squadron", "general"),
                baseRelevance = 0.70f,
            ),
            TextPhraseRule(
                featureId = "setting.futuristic_society",
                strongPhrases = listOf("distant future", "cybernetic", "space colony", "dystopian city"),
                weakKeywords = listOf("futuristic", "android", "cyber", "spacecraft", "ai"),
                baseRelevance = 0.70f,
            ),
            TextPhraseRule(
                featureId = "setting.alternate_world",
                strongPhrases = listOf(
                    "transported to another world",
                    "reincarnated into",
                    "summoned to a parallel world",
                ),
                weakKeywords = listOf("another world", "parallel world", "reincarnated"),
                baseRelevance = 0.74f,
            ),
            TextPhraseRule(
                featureId = "tone.wholesome_healing",
                strongPhrases = listOf("heartwarming", "healing journey", "gentle slice of life"),
                weakKeywords = listOf("cozy", "wholesome", "warmth", "peaceful"),
                baseRelevance = 0.68f,
            ),
            TextPhraseRule(
                featureId = "tone.dark_serious",
                strongPhrases = listOf("dark and gritty", "brutal reality", "grim world"),
                weakKeywords = listOf("tragic", "bleak", "brutal", "despair"),
                baseRelevance = 0.68f,
            ),
        )
    }
}
