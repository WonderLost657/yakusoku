package tachiyomi.domain.contentsense.model

import kotlinx.serialization.Serializable

object ContentTaxonomySchema {
    const val TAXONOMY_VERSION: Int = 1
}

@Serializable
enum class TaxonomyDimension {
    GENRE,
    NARRATIVE_THEME,
    CHARACTER_TRAIT,
    STORYTELLING,
    SETTING,
    SCENE_CHARACTERISTIC,
    TONE_MOOD,
    FORMAT_STRUCTURE,
}

@Serializable
enum class FeaturePresenceState {
    PRESENT,
    UNCERTAIN,
    UNKNOWN,
    NEGATED_IN_TEXT,
}

@Serializable
data class TaxonomyFeature(
    val id: String,
    val dimension: TaxonomyDimension,
    val displayName: String,
    val parentId: String? = null,
    val relatedIds: List<String> = emptyList(),
    val synonyms: List<String> = emptyList(),
    val specificity: Float = 0.6f,
    val isSpoilerSensitive: Boolean = false,
)

/**
 * Extensible, normalized anime content taxonomy (beyond broad genres).
 *
 * Principle: absence of a feature annotation is NEVER treated as proof that
 * the feature is absent from the content.
 */
object ContentTaxonomyRegistry {

    private val invalidCharacters = Regex("""[^\p{L}\p{N}\s._-]""")
    private val separators = Regex("""[-_\s]+""")
    private val features: List<TaxonomyFeature> = listOf(
        // ==================== GENRE ====================
        f(
            "genre.action",
            TaxonomyDimension.GENRE,
            "Action",
            synonyms = listOf("action", "battle", "combat"),
            specificity = 0.30f,
        ),
        f(
            "genre.adventure",
            TaxonomyDimension.GENRE,
            "Adventure",
            synonyms = listOf("adventure", "journey", "quest"),
            specificity = 0.30f,
        ),
        f(
            "genre.comedy",
            TaxonomyDimension.GENRE,
            "Comedy",
            synonyms = listOf("comedy", "humor", "humour", "parody", "satire"),
            specificity = 0.30f,
        ),
        f("genre.drama", TaxonomyDimension.GENRE, "Drama", synonyms = listOf("drama", "dramatic"), specificity = 0.30f),
        f(
            "genre.fantasy",
            TaxonomyDimension.GENRE,
            "Fantasy",
            synonyms = listOf("fantasy", "magic", "mahou"),
            specificity = 0.30f,
        ),
        f(
            "genre.mystery",
            TaxonomyDimension.GENRE,
            "Mystery",
            synonyms = listOf("mystery", "whodunit", "detective"),
            specificity = 0.35f,
        ),
        f(
            "genre.psychological",
            TaxonomyDimension.GENRE,
            "Psychological",
            synonyms = listOf("psychological", "mind games", "thriller"),
            specificity = 0.45f,
        ),
        f(
            "genre.romance",
            TaxonomyDimension.GENRE,
            "Romance",
            synonyms = listOf("romance", "romantic", "love story"),
            specificity = 0.35f,
        ),
        f(
            "genre.sci_fi",
            TaxonomyDimension.GENRE,
            "Science Fiction",
            synonyms = listOf("sci-fi", "science fiction", "scifi", "cyberpunk", "space opera", "mecha"),
            specificity = 0.35f,
        ),
        f(
            "genre.slice_of_life",
            TaxonomyDimension.GENRE,
            "Slice of Life",
            synonyms = listOf("slice of life", "iyashikei", "everyday life"),
            specificity = 0.40f,
        ),
        f(
            "genre.sports",
            TaxonomyDimension.GENRE,
            "Sports",
            synonyms = listOf("sports", "athletic", "tournament sport"),
            specificity = 0.40f,
        ),
        f(
            "genre.supernatural",
            TaxonomyDimension.GENRE,
            "Supernatural",
            synonyms = listOf("supernatural", "occult", "paranormal"),
            specificity = 0.35f,
        ),
        f(
            "genre.thriller",
            TaxonomyDimension.GENRE,
            "Thriller",
            synonyms = listOf("thriller", "suspense"),
            specificity = 0.40f,
        ),
        f(
            "genre.horror",
            TaxonomyDimension.GENRE,
            "Horror",
            synonyms = listOf("horror", "gore", "body horror"),
            specificity = 0.45f,
        ),
        f(
            "genre.music",
            TaxonomyDimension.GENRE,
            "Music",
            synonyms = listOf("music", "idol", "band"),
            specificity = 0.45f,
        ),

        // ==================== NARRATIVE THEMES ====================
        f(
            "theme.political_intrigue",
            TaxonomyDimension.NARRATIVE_THEME,
            "Political Intrigue",
            relatedIds = listOf("theme.kingdom_building", "theme.strategic_conflict", "setting.political_institution"),
            synonyms = listOf(
                "politics",
                "political",
                "political intrigue",
                "court intrigue",
                "diplomacy",
                "geopolitics",
                "conspiracy",
                "statecraft",
            ),
            specificity = 0.80f,
        ),
        f(
            "theme.kingdom_building",
            TaxonomyDimension.NARRATIVE_THEME,
            "Kingdom Building",
            parentId = "theme.political_intrigue",
            relatedIds = listOf("theme.leadership", "theme.strategic_conflict", "story.long_term_planning"),
            synonyms = listOf(
                "kingdom building",
                "nation building",
                "territory management",
                "civilization building",
                "governance",
            ),
            specificity = 0.85f,
        ),
        f(
            "theme.psychological_competition",
            TaxonomyDimension.NARRATIVE_THEME,
            "Psychological Competition",
            relatedIds = listOf("genre.psychological", "theme.strategic_conflict", "char.strategic_mastermind"),
            synonyms = listOf(
                "psychological competition",
                "mind games",
                "death game",
                "high stakes",
                "gambling",
                "mental battle",
                "outwit",
            ),
            specificity = 0.82f,
        ),
        f(
            "theme.strategic_conflict",
            TaxonomyDimension.NARRATIVE_THEME,
            "Strategic Conflict",
            relatedIds = listOf(
                "story.tactical_problem_solving",
                "theme.political_intrigue",
                "setting.military_organization",
            ),
            synonyms = listOf(
                "strategy",
                "tactics",
                "tactical warfare",
                "war",
                "military strategy",
                "strategic conflict",
                "battle of wits",
            ),
            specificity = 0.78f,
        ),
        f(
            "theme.power_progression",
            TaxonomyDimension.NARRATIVE_THEME,
            "Power Progression",
            relatedIds = listOf("char.underdog", "char.character_growth", "scene.training_sequence"),
            synonyms = listOf(
                "power progression",
                "leveling",
                "cultivation",
                "training arc",
                "getting stronger",
                "martial arts",
            ),
            specificity = 0.72f,
        ),
        f(
            "theme.survival",
            TaxonomyDimension.NARRATIVE_THEME,
            "Survival",
            relatedIds = listOf("genre.thriller", "theme.betrayal"),
            synonyms = listOf("survival", "post-apocalyptic", "death game", "battle royale", "stranded"),
            specificity = 0.70f,
        ),
        f(
            "theme.rivalry",
            TaxonomyDimension.NARRATIVE_THEME,
            "Rivalry",
            relatedIds = listOf("theme.competition", "char.character_growth"),
            synonyms = listOf("rivalry", "rival", "archrival", "competition"),
            specificity = 0.65f,
        ),
        f(
            "theme.investigation",
            TaxonomyDimension.NARRATIVE_THEME,
            "Investigation",
            relatedIds = listOf("genre.mystery", "story.unexpected_revelation", "scene.mystery_revelation"),
            synonyms = listOf(
                "investigation",
                "detective",
                "crime",
                "forensic",
                "solve the mystery",
                "police",
                "espionage",
            ),
            specificity = 0.75f,
        ),
        f(
            "theme.redemption",
            TaxonomyDimension.NARRATIVE_THEME,
            "Redemption",
            relatedIds = listOf("char.character_growth", "char.morally_ambiguous_protagonist"),
            synonyms = listOf("redemption", "atonement", "second chance", "forgive", "rehabilitation"),
            specificity = 0.75f,
            isSpoilerSensitive = true,
        ),
        f(
            "theme.betrayal",
            TaxonomyDimension.NARRATIVE_THEME,
            "Betrayal",
            relatedIds = listOf("theme.political_intrigue", "story.unexpected_revelation"),
            synonyms = listOf("betrayal", "treachery", "double-cross", "backstab", "traitor"),
            specificity = 0.78f,
            isSpoilerSensitive = true,
        ),
        f(
            "theme.leadership",
            TaxonomyDimension.NARRATIVE_THEME,
            "Leadership",
            relatedIds = listOf("char.competent_leader", "theme.kingdom_building"),
            synonyms = listOf("leadership", "commander", "captain", "ruler", "leads a faction"),
            specificity = 0.72f,
        ),
        f(
            "theme.friendship",
            TaxonomyDimension.NARRATIVE_THEME,
            "Friendship",
            relatedIds = listOf("char.ensemble_driven"),
            synonyms = listOf("friendship", "camaraderie", "bonds", "found family", "companionship"),
            specificity = 0.60f,
        ),
        f(
            "theme.revenge",
            TaxonomyDimension.NARRATIVE_THEME,
            "Revenge",
            relatedIds = listOf("char.morally_ambiguous_protagonist", "theme.betrayal"),
            synonyms = listOf("revenge", "vengeance", "retribution"),
            specificity = 0.74f,
        ),
        f(
            "theme.time_manipulation",
            TaxonomyDimension.NARRATIVE_THEME,
            "Time Manipulation",
            relatedIds = listOf("genre.sci_fi", "theme.investigation"),
            synonyms = listOf("time manipulation", "time travel", "time loop", "temporal"),
            specificity = 0.80f,
        ),
        f(
            "theme.economics_trade",
            TaxonomyDimension.NARRATIVE_THEME,
            "Economics & Trade",
            relatedIds = listOf("theme.kingdom_building", "scene.negotiation"),
            synonyms = listOf("economics", "merchant", "trade", "commerce", "finance", "currency"),
            specificity = 0.85f,
        ),
        f(
            "theme.existential_philosophy",
            TaxonomyDimension.NARRATIVE_THEME,
            "Existential & Philosophical",
            relatedIds = listOf("genre.psychological", "story.dialogue_driven"),
            synonyms = listOf(
                "philosophy",
                "philosophical",
                "existential",
                "human nature",
                "memory",
                "mortality",
                "identity",
            ),
            specificity = 0.80f,
        ),

        // ==================== CHARACTER CHARACTERISTICS ====================
        f(
            "char.intelligent_protagonist",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Intelligent Protagonist",
            relatedIds = listOf("char.strategic_mastermind", "char.calculated_decision_making"),
            synonyms = listOf(
                "intelligent protagonist",
                "genius",
                "smart male lead",
                "smart female lead",
                "clever protagonist",
                "analytical protagonist",
                "prodigy",
            ),
            specificity = 0.76f,
        ),
        f(
            "char.strategic_mastermind",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Strategic Mastermind",
            parentId = "char.intelligent_protagonist",
            relatedIds = listOf("theme.strategic_conflict", "story.long_term_planning"),
            synonyms = listOf("mastermind", "tactician", "strategist", "schemer", "manipulator"),
            specificity = 0.85f,
        ),
        f(
            "char.calculated_decision_making",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Calculated Decision-Making",
            parentId = "char.intelligent_protagonist",
            synonyms = listOf("calculated", "pragmatic", "methodical", "rational", "coldly logical"),
            specificity = 0.80f,
        ),
        f(
            "char.proactive_protagonist",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Proactive Protagonist",
            synonyms = listOf("proactive", "ambitious", "driven protagonist", "takes initiative"),
            specificity = 0.75f,
        ),
        f(
            "char.underdog",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Underdog",
            relatedIds = listOf("theme.power_progression", "char.character_growth"),
            synonyms = listOf("underdog", "weakest", "zero to hero", "outmatched", "disadvantaged"),
            specificity = 0.72f,
        ),
        f(
            "char.overpowered_protagonist",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Overpowered Protagonist",
            synonyms = listOf("overpowered", "op protagonist", "unbeatable", "overwhelming strength"),
            specificity = 0.75f,
        ),
        f(
            "char.morally_ambiguous_protagonist",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Morally Ambiguous Protagonist",
            relatedIds = listOf("tone.dark_serious", "theme.revenge"),
            synonyms = listOf(
                "anti-hero",
                "antihero",
                "morally grey",
                "morally ambiguous",
                "ruthless protagonist",
                "villainess",
                "villain protagonist",
            ),
            specificity = 0.80f,
        ),
        f(
            "char.competent_leader",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Competent Leader",
            relatedIds = listOf("theme.leadership", "theme.kingdom_building"),
            synonyms = listOf("competent leader", "capable commander", "inspiring leader", "charismatic leader"),
            specificity = 0.78f,
        ),
        f(
            "char.character_growth",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Character Growth",
            relatedIds = listOf("theme.redemption", "scene.character_development"),
            synonyms = listOf("character growth", "coming of age", "maturation", "self-discovery"),
            specificity = 0.68f,
        ),
        f(
            "char.ensemble_driven",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Ensemble-Driven Narrative",
            relatedIds = listOf("story.multiple_perspective", "theme.friendship"),
            synonyms = listOf("ensemble cast", "ensemble", "large cast", "multiple main characters"),
            specificity = 0.72f,
        ),
        f(
            "char.stoic_composed",
            TaxonomyDimension.CHARACTER_TRAIT,
            "Stoic / Composed",
            synonyms = listOf("stoic", "kuudere", "composed", "calm under pressure"),
            specificity = 0.74f,
        ),

        // ==================== STORYTELLING ====================
        f(
            "story.single_protagonist_focus",
            TaxonomyDimension.STORYTELLING,
            "Single-Protagonist Focus",
            synonyms = listOf("single protagonist", "first-person perspective", "solo journey"),
            specificity = 0.68f,
        ),
        f(
            "story.multiple_perspective",
            TaxonomyDimension.STORYTELLING,
            "Multiple-Perspective Narrative",
            relatedIds = listOf("char.ensemble_driven"),
            synonyms = listOf("multiple perspectives", "multi-pov", "shifting viewpoints", "achronic", "nonlinear"),
            specificity = 0.78f,
        ),
        f(
            "story.slow_burn",
            TaxonomyDimension.STORYTELLING,
            "Slow-Burn Development",
            relatedIds = listOf("story.long_term_planning"),
            synonyms = listOf("slow burn", "slow-paced", "gradual buildup", "atmospheric pacing"),
            specificity = 0.75f,
        ),
        f(
            "story.fast_paced",
            TaxonomyDimension.STORYTELLING,
            "Fast-Paced Progression",
            synonyms = listOf("fast-paced", "breakneck", "relentless pacing", "high-tempo"),
            specificity = 0.70f,
        ),
        f(
            "story.dialogue_driven",
            TaxonomyDimension.STORYTELLING,
            "Dialogue-Driven Storytelling",
            relatedIds = listOf("scene.negotiation", "scene.exposition"),
            synonyms = listOf("dialogue-driven", "dialogue heavy", "verbal sparring", "banter", "conversational"),
            specificity = 0.78f,
        ),
        f(
            "story.tactical_problem_solving",
            TaxonomyDimension.STORYTELLING,
            "Tactical Problem-Solving",
            relatedIds = listOf("theme.strategic_conflict", "char.strategic_mastermind"),
            synonyms = listOf("tactical", "problem solving", "outsmarting", "clever solution", "ingenious"),
            specificity = 0.78f,
        ),
        f(
            "story.long_term_planning",
            TaxonomyDimension.STORYTELLING,
            "Long-Term Planning",
            relatedIds = listOf("theme.kingdom_building", "story.slow_burn"),
            synonyms = listOf("long-term plan", "long game", "multi-year scheme", "grand plan"),
            specificity = 0.82f,
        ),
        f(
            "story.unexpected_revelation",
            TaxonomyDimension.STORYTELLING,
            "Unexpected Revelation",
            relatedIds = listOf("scene.mystery_revelation", "theme.betrayal"),
            synonyms = listOf("plot twist", "twist", "revelation", "shocking truth"),
            specificity = 0.74f,
            isSpoilerSensitive = true,
        ),
        f(
            "story.episodic",
            TaxonomyDimension.STORYTELLING,
            "Episodic Storytelling",
            synonyms = listOf("episodic", "monster of the week", "standalone episodes", "anthology"),
            specificity = 0.75f,
        ),
        f(
            "story.continuous_narrative",
            TaxonomyDimension.STORYTELLING,
            "Continuous Narrative",
            synonyms = listOf("continuous narrative", "serialized", "overarching plot"),
            specificity = 0.65f,
        ),

        // ==================== SETTING ====================
        f(
            "setting.medieval_fantasy",
            TaxonomyDimension.SETTING,
            "Medieval Fantasy",
            relatedIds = listOf("genre.fantasy"),
            synonyms = listOf("medieval", "sword and sorcery", "feudal fantasy", "kingdom", "magic academy"),
            specificity = 0.70f,
        ),
        f(
            "setting.modern_society",
            TaxonomyDimension.SETTING,
            "Modern Society",
            synonyms = listOf("contemporary", "modern", "urban", "tokyo", "present day", "workplace"),
            specificity = 0.55f,
        ),
        f(
            "setting.school",
            TaxonomyDimension.SETTING,
            "School",
            relatedIds = listOf("setting.modern_society"),
            synonyms = listOf("school", "high school", "academy", "university", "college", "classroom"),
            specificity = 0.60f,
        ),
        f(
            "setting.political_institution",
            TaxonomyDimension.SETTING,
            "Political Institution",
            relatedIds = listOf("theme.political_intrigue"),
            synonyms = listOf("imperial court", "parliament", "senate", "noble house", "royal palace", "government"),
            specificity = 0.80f,
        ),
        f(
            "setting.military_organization",
            TaxonomyDimension.SETTING,
            "Military Organization",
            relatedIds = listOf("theme.strategic_conflict"),
            synonyms = listOf("military", "army", "regiment", "navy", "fleet", "special forces", "knight order"),
            specificity = 0.75f,
        ),
        f(
            "setting.futuristic_society",
            TaxonomyDimension.SETTING,
            "Futuristic Society",
            relatedIds = listOf("genre.sci_fi"),
            synonyms = listOf("futuristic", "cyberpunk", "space", "dystopia", "post-apocalyptic", "sci-fi world"),
            specificity = 0.70f,
        ),
        f(
            "setting.alternate_world",
            TaxonomyDimension.SETTING,
            "Alternate World",
            relatedIds = listOf("genre.fantasy"),
            synonyms = listOf("isekai", "alternate world", "parallel world", "another world", "reincarnation"),
            specificity = 0.68f,
        ),
        f(
            "setting.historical",
            TaxonomyDimension.SETTING,
            "Historical",
            synonyms = listOf("historical", "sengoku", "edo", "meiji", "victorian", "ancient china", "taisho"),
            specificity = 0.72f,
        ),

        // ==================== SCENE CHARACTERISTICS ====================
        f(
            "scene.strategic_revelation",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Strategic Revelation",
            relatedIds = listOf("theme.strategic_conflict", "story.tactical_problem_solving"),
            synonyms = listOf("strategic revelation", "trap sprung", "plan revealed"),
            specificity = 0.85f,
            isSpoilerSensitive = true,
        ),
        f(
            "scene.negotiation",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Negotiation",
            relatedIds = listOf("theme.political_intrigue", "story.dialogue_driven"),
            synonyms = listOf("negotiation", "bargaining", "treaty", "diplomatic talk", "deal"),
            specificity = 0.85f,
        ),
        f(
            "scene.psychological_confrontation",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Psychological Confrontation",
            relatedIds = listOf("theme.psychological_competition"),
            synonyms = listOf("psychological confrontation", "interrogation", "mind game", "standoff"),
            specificity = 0.84f,
        ),
        f(
            "scene.intellectual_competition",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Intellectual Competition",
            relatedIds = listOf("theme.psychological_competition"),
            synonyms = listOf("intellectual competition", "debate", "chess", "match of wits"),
            specificity = 0.84f,
        ),
        f(
            "scene.character_development",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Character Development",
            relatedIds = listOf("char.character_growth"),
            synonyms = listOf("character development", "backstory", "turning point", "confession"),
            specificity = 0.75f,
        ),
        f(
            "scene.emotional_reconciliation",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Emotional Reconciliation",
            relatedIds = listOf("genre.drama"),
            synonyms = listOf("reconciliation", "apology", "forgiveness", "tearful reunion"),
            specificity = 0.82f,
        ),
        f(
            "scene.romantic_interaction",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Romantic Interaction",
            relatedIds = listOf("genre.romance"),
            synonyms = listOf("romantic interaction", "date", "confession of love"),
            specificity = 0.78f,
        ),
        f(
            "scene.comedic_sequence",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Comedic Sequence",
            relatedIds = listOf("genre.comedy"),
            synonyms = listOf("comedic", "gag", "slapstick", "comic relief"),
            specificity = 0.72f,
        ),
        f(
            "scene.exposition",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Exposition",
            relatedIds = listOf("story.dialogue_driven"),
            synonyms = listOf("exposition", "briefing", "explanation", "lore dump"),
            specificity = 0.70f,
        ),
        f(
            "scene.action_sequence",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Action Sequence",
            relatedIds = listOf("genre.action"),
            synonyms = listOf("action sequence", "fight scene", "duel", "skirmish", "sakuga battle"),
            specificity = 0.70f,
        ),
        f(
            "scene.training_sequence",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Training Sequence",
            relatedIds = listOf("theme.power_progression"),
            synonyms = listOf("training", "practice", "sparring"),
            specificity = 0.78f,
        ),
        f(
            "scene.mystery_revelation",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Mystery Revelation",
            relatedIds = listOf("theme.investigation", "story.unexpected_revelation"),
            synonyms = listOf("mystery revelation", "culprit revealed", "clue uncovered"),
            specificity = 0.84f,
            isSpoilerSensitive = true,
        ),
        f(
            "scene.world_building",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "World-Building Sequence",
            relatedIds = listOf("setting.alternate_world"),
            synonyms = listOf("world-building", "world building", "magic system explanation", "history lesson"),
            specificity = 0.78f,
        ),
        f(
            "scene.opening_ending_recap",
            TaxonomyDimension.SCENE_CHARACTERISTIC,
            "Opening, Ending, or Recap",
            synonyms = listOf("opening", "ending", "recap", "op", "ed", "credits", "preview"),
            specificity = 0.90f,
        ),

        // ==================== TONE / MOOD ====================
        f(
            "tone.dark_serious",
            TaxonomyDimension.TONE_MOOD,
            "Dark & Serious",
            synonyms = listOf("dark", "tragic", "grim", "bleak", "noir", "serious"),
            specificity = 0.70f,
        ),
        f(
            "tone.melancholic",
            TaxonomyDimension.TONE_MOOD,
            "Melancholic / Bittersweet",
            synonyms = listOf("melancholic", "bittersweet", "tragedy", "poignant"),
            specificity = 0.76f,
        ),
        f(
            "tone.wholesome_healing",
            TaxonomyDimension.TONE_MOOD,
            "Wholesome & Healing",
            synonyms = listOf("iyashikei", "wholesome", "heartwarming", "healing", "cozy"),
            specificity = 0.76f,
        ),
        f(
            "tone.tense_suspenseful",
            TaxonomyDimension.TONE_MOOD,
            "Tense & Suspenseful",
            synonyms = listOf("suspenseful", "tense", "nerve-wracking", "thrilling"),
            specificity = 0.74f,
        ),

        // ==================== FORMAT / STRUCTURE ====================
        f(
            "format.tv",
            TaxonomyDimension.FORMAT_STRUCTURE,
            "TV Series",
            synonyms = listOf("tv", "tv series"),
            specificity = 0.40f,
        ),
        f(
            "format.movie",
            TaxonomyDimension.FORMAT_STRUCTURE,
            "Feature Film",
            synonyms = listOf("movie", "film"),
            specificity = 0.50f,
        ),
        f(
            "format.ova_special",
            TaxonomyDimension.FORMAT_STRUCTURE,
            "OVA / Special",
            synonyms = listOf("ova", "special", "oad"),
            specificity = 0.55f,
        ),
        f(
            "format.short_form",
            TaxonomyDimension.FORMAT_STRUCTURE,
            "Short-Form",
            synonyms = listOf("tv_short", "short"),
            specificity = 0.60f,
        ),
    )

    private val byId: Map<String, TaxonomyFeature> = features.associateBy { it.id }

    private val byNormalizedAlias: Map<String, TaxonomyFeature> = buildMap {
        for (feature in features) {
            put(normalizeKey(feature.id), feature)
            put(normalizeKey(feature.displayName), feature)
            for (syn in feature.synonyms) {
                put(normalizeKey(syn), feature)
            }
        }
    }

    fun allFeatures(): List<TaxonomyFeature> = features

    fun getById(featureId: String): TaxonomyFeature? = byId[featureId]

    fun resolveTag(rawTag: String): TaxonomyFeature? {
        // Resolve common provider labels against the final alias map, including collisions.
        byNormalizedAlias[rawTag.lowercase()]?.let { return it }
        val norm = normalizeKey(rawTag)
        if (norm.isBlank()) return null
        return byNormalizedAlias[norm]
    }

    fun ancestorsOf(featureId: String): List<TaxonomyFeature> {
        val out = mutableListOf<TaxonomyFeature>()
        val visited = mutableSetOf(featureId)
        var current = byId[featureId]?.parentId
        while (current != null && visited.add(current)) {
            val parent = byId[current] ?: break
            out.add(parent)
            current = parent.parentId
        }
        return out
    }

    fun descendantsOf(featureId: String): List<TaxonomyFeature> {
        return features.filter { it.parentId == featureId }
    }

    fun relatedOf(featureId: String): List<TaxonomyFeature> {
        return byId[featureId]?.relatedIds.orEmpty().mapNotNull { byId[it] }
    }

    fun normalizeKey(raw: String): String {
        return raw.lowercase()
            .replace('&', ' ')
            .replace(invalidCharacters, " ")
            .replace(separators, " ")
            .trim()
    }

    private fun f(
        id: String,
        dimension: TaxonomyDimension,
        displayName: String,
        parentId: String? = null,
        relatedIds: List<String> = emptyList(),
        synonyms: List<String> = emptyList(),
        specificity: Float = 0.6f,
        isSpoilerSensitive: Boolean = false,
    ): TaxonomyFeature = TaxonomyFeature(
        id = id,
        dimension = dimension,
        displayName = displayName,
        parentId = parentId,
        relatedIds = relatedIds,
        synonyms = synonyms,
        specificity = specificity,
        isSpoilerSensitive = isSpoilerSensitive,
    )
}
