package tachiyomi.domain.tasterank

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.contentsense.model.CanonicalAnimeIdentity
import tachiyomi.domain.contentsense.model.CharacterContentProfile
import tachiyomi.domain.contentsense.model.CharacterRole
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ExtractionMethod
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.MetadataProvenance
import tachiyomi.domain.contentsense.model.SeasonAdaptationType
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.CharacterPreference
import tachiyomi.domain.tastefusion.model.ConditionalPreference
import tachiyomi.domain.tastefusion.model.ConfidenceCategory
import tachiyomi.domain.tastefusion.model.EvidenceQualitySummary
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.FeatureOriginKind
import tachiyomi.domain.tastefusion.model.FeaturePreference
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.model.TastePreferenceExplanation
import tachiyomi.domain.tastefusion.model.TasteProfileStats
import tachiyomi.domain.tasterank.ml.ArtifactValidationResult
import tachiyomi.domain.tasterank.ml.CompactMlpRankerModel
import tachiyomi.domain.tasterank.ml.DeepResidualMlpRankerModel
import tachiyomi.domain.tasterank.ml.LabelProvenanceKind
import tachiyomi.domain.tasterank.ml.LabeledRankingExample
import tachiyomi.domain.tasterank.ml.LinearRankerModel
import tachiyomi.domain.tasterank.ml.ModelArtifactValidator
import tachiyomi.domain.tasterank.ml.SerializedModelArtifact
import tachiyomi.domain.tasterank.ml.TasteRankFeatureSchemaV1
import tachiyomi.domain.tasterank.ml.TasteRankOfflineTrainer
import tachiyomi.domain.tasterank.model.CandidateLanguageMetadata
import tachiyomi.domain.tasterank.model.CandidateWatchStatus
import tachiyomi.domain.tasterank.model.EligibilityDecision
import tachiyomi.domain.tasterank.model.LanguageAvailabilityStatus
import tachiyomi.domain.tasterank.model.LanguageCompatibilityMode
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.model.UnknownLanguagePolicy
import tachiyomi.domain.tasterank.service.CandidateContentNormalizer
import tachiyomi.domain.tasterank.service.ConditionalPreferenceRefiner
import tachiyomi.domain.tasterank.service.HierarchicalTaxonomyDeduplicator
import tachiyomi.domain.tasterank.service.RawCandidateMetadata
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.TasteRankEvalScenario
import tachiyomi.domain.tasterank.service.TasteRankEvaluator
import tachiyomi.domain.tasterank.service.TasteRankStatisticalScorer
import kotlin.math.abs

class TasteRankDomainTest {

    private val normalizer = CandidateContentNormalizer()
    private val engine = TasteRankEngine()
    private val nowMs = 1_765_000_000_000L

    @Test
    fun `cold start ranks quality and freshness conservatively without fabricating taste`() {
        val coldProfile = TasteFusionProfile(isColdStart = true)
        val c1 = candidate("anilist:1", "Top Show", genres = listOf("Drama"), score = 0.92f, year = 2026)
        val c2 = candidate("anilist:2", "Old Mid Show", genres = listOf("Action"), score = 0.55f, year = 2012)

        val res = engine.rank(listOf(c2, c1), coldProfile, TasteRankRequest(limit = 5))
        assertFalse(res.isPersonalized)
        assertEquals("anilist:1", res.ranked.first().candidate.content.canonicalAnimeKey)
        assertTrue(res.ranked.first().explanation.isSpoilerSafe)
        assertTrue(res.ranked.first().breakdown.confidenceLimitations.isNotEmpty())
    }

    @Test
    fun `explicit exclusion and dislikes cannot be overridden by inferred taste`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp("genre.action", TaxonomyDimension.GENRE, 0.95f, 0.95f),
                fp("theme.survival", TaxonomyDimension.NARRATIVE_THEME, 0.40f, 0.35f),
            ),
            explicit = ExplicitTastePreferences(
                hardExcludedFeatureIds = setOf("theme.survival"),
                notInterestedAnimeKeys = setOf("anilist:20"),
                preferredFeatureIds = setOf("genre.drama"),
            ),
        )

        val excludedByFeature = candidate(
            "anilist:10",
            "Survival Action",
            features = listOf(
                "genre.action" to 0.9f,
                "theme.survival" to 0.9f,
            ),
        )
        val excludedByKey = candidate("anilist:20", "Not Interested Action", features = listOf("genre.action" to 0.9f))
        val dramaExplicit =
            candidate("anilist:30", "Drama Pick", features = listOf("genre.drama" to 0.85f), score = 0.70f)

        val res = engine.rank(listOf(excludedByFeature, excludedByKey, dramaExplicit), profile)
        val keys = res.ranked.map { it.candidate.content.canonicalAnimeKey }
        assertEquals(listOf("anilist:30"), keys)
    }

    @Test
    fun `weak inferred preference never overrides explicit preference`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp("genre.comedy", TaxonomyDimension.GENRE, -0.35f, 0.25f, status = PreferenceStatus.WEAK_NEGATIVE),
                fp("genre.action", TaxonomyDimension.GENRE, 0.30f, 0.25f, status = PreferenceStatus.WEAK_POSITIVE),
            ),
            explicit = ExplicitTastePreferences(
                preferredFeatureIds = setOf("genre.comedy"),
                dislikedFeatureIds = setOf("genre.action"),
            ),
        )
        val comedy = candidate("anilist:1", "Comedy Explicit", features = listOf("genre.comedy" to 0.9f), score = 0.75f)
        val action = candidate("anilist:2", "Action Disliked", features = listOf("genre.action" to 0.9f), score = 0.85f)

        val res = engine.rank(listOf(action, comedy), profile)
        assertEquals("anilist:1", res.ranked.first().candidate.content.canonicalAnimeKey)
        assertTrue(res.ranked.first().breakdown.explicitEffect > 0f)
    }

    @Test
    fun `language intelligence distinguishes unknown from confirmed incompatibility`() {
        val profile = profileWithFeatures(
            features = listOf(fp("genre.mystery", TaxonomyDimension.GENRE, 0.85f, 0.85f)),
        )
        val dubConfirmed = candidate(
            "anilist:1",
            "Mystery Dub",
            features = listOf("genre.mystery" to 0.9f),
            lang = CandidateLanguageMetadata(confirmedDubAvailable = true, confirmedSubAvailable = true),
        )
        val unknownLang = candidate(
            "anilist:2",
            "Mystery Unknown Lang",
            features = listOf("genre.mystery" to 0.9f),
            lang = CandidateLanguageMetadata(),
        )
        val subOnly = candidate(
            "anilist:3",
            "Mystery Sub Only",
            features = listOf("genre.mystery" to 0.9f),
            lang = CandidateLanguageMetadata(confirmedDubAvailable = false, confirmedSubAvailable = true),
        )

        // Soft PREFER_DUB: keeps unknown, ranks dubConfirmed >= unknownLang > subOnly
        val softRes = engine.rank(
            listOf(subOnly, unknownLang, dubConfirmed),
            profile,
            TasteRankRequest(languageMode = LanguageCompatibilityMode.PREFER_DUB),
        )
        assertEquals(3, softRes.ranked.size)
        assertEquals("anilist:1", softRes.ranked[0].candidate.content.canonicalAnimeKey)
        assertEquals("anilist:2", softRes.ranked[1].candidate.content.canonicalAnimeKey)
        assertEquals(LanguageAvailabilityStatus.UNKNOWN, softRes.ranked[1].breakdown.languageStatus)
        assertEquals("anilist:3", softRes.ranked[2].candidate.content.canonicalAnimeKey)

        // STRICT_DUB_ONLY with ALLOW_UNKNOWN_EXCLUDE_CONFIRMED_MISMATCH removes subOnly only
        val strictExcludeMismatch = engine.rank(
            listOf(subOnly, unknownLang, dubConfirmed),
            profile,
            TasteRankRequest(
                languageMode = LanguageCompatibilityMode.STRICT_DUB_ONLY,
                unknownLanguagePolicy = UnknownLanguagePolicy.ALLOW_UNKNOWN_EXCLUDE_CONFIRMED_MISMATCH,
            ),
        )
        assertEquals(
            listOf("anilist:1", "anilist:2"),
            strictExcludeMismatch.ranked.map {
                it.candidate.content.canonicalAnimeKey
            },
        )

        // STRICT_DUB_ONLY with REQUIRE_CONFIRMED_MATCH keeps only dubConfirmed
        val strictConfirmed = engine.rank(
            listOf(subOnly, unknownLang, dubConfirmed),
            profile,
            TasteRankRequest(
                languageMode = LanguageCompatibilityMode.STRICT_DUB_ONLY,
                unknownLanguagePolicy = UnknownLanguagePolicy.REQUIRE_CONFIRMED_MATCH,
            ),
        )
        assertEquals(listOf("anilist:1"), strictConfirmed.ranked.map { it.candidate.content.canonicalAnimeKey })
    }

    @Test
    fun `long term vs recent interests shift ranking by context`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp(
                    "genre.sci_fi",
                    TaxonomyDimension.GENRE,
                    longAffinity = 0.90f,
                    recentAffinity = 0.10f,
                    conf = 0.90f,
                    recentConf = 0.80f,
                ),
                fp(
                    "genre.romance",
                    TaxonomyDimension.GENRE,
                    longAffinity = 0.15f,
                    recentAffinity = 0.92f,
                    conf = 0.85f,
                    recentConf = 0.90f,
                ),
            ),
        )
        val sciFi = candidate("anilist:1", "Classic Sci-Fi", features = listOf("genre.sci_fi" to 0.9f), score = 0.80f)
        val romance =
            candidate("anilist:2", "Recent Romance", features = listOf("genre.romance" to 0.9f), score = 0.80f)

        val discovery = engine.rank(
            listOf(romance, sciFi),
            profile,
            TasteRankRequest(context = RecommendationContext.PERSONALIZED_DISCOVERY),
        )
        val recent = engine.rank(
            listOf(sciFi, romance),
            profile,
            TasteRankRequest(context = RecommendationContext.RECENT_INTERESTS),
        )

        assertEquals("anilist:1", discovery.ranked.first().candidate.content.canonicalAnimeKey)
        assertEquals("anilist:2", recent.ranked.first().candidate.content.canonicalAnimeKey)
    }

    @Test
    fun `high affinity low confidence does not beat strong confident preference`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp(
                    "theme.time_manipulation",
                    TaxonomyDimension.NARRATIVE_THEME,
                    0.95f,
                    0.12f,
                    status = PreferenceStatus.WEAK_POSITIVE,
                ),
                fp(
                    "theme.political_intrigue",
                    TaxonomyDimension.NARRATIVE_THEME,
                    0.82f,
                    0.92f,
                    status = PreferenceStatus.STRONG_POSITIVE,
                ),
            ),
        )
        val lowConf =
            candidate(
                "anilist:1",
                "Time Loop Speculative",
                features = listOf("theme.time_manipulation" to 0.9f),
                score = 0.8f,
            )
        val highConf =
            candidate(
                "anilist:2",
                "Court Politics",
                features = listOf("theme.political_intrigue" to 0.9f),
                score = 0.8f,
            )

        val res = engine.rank(listOf(lowConf, highConf), profile)
        assertEquals("anilist:2", res.ranked.first().candidate.content.canonicalAnimeKey)
        assertTrue(res.ranked[0].breakdown.overallConfidence > res.ranked[1].breakdown.overallConfidence)
    }

    @Test
    fun `unknown preferences are not negative evidence and contradictory evidence stays bounded`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp(
                    "genre.action",
                    TaxonomyDimension.GENRE,
                    0.10f,
                    0.50f,
                    status = PreferenceStatus.CONFLICTED,
                    contradiction = 0.85f,
                ),
                fp("genre.fantasy", TaxonomyDimension.GENRE, 0.80f, 0.85f),
            ),
        )
        val withUnknowns = candidate(
            "anilist:1",
            "Fantasy + Unknowns",
            features = listOf(
                "genre.fantasy" to 0.9f,
                "theme.economics_trade" to 0.8f,
                "setting.alternate_world" to 0.8f,
            ),
        )
        val scorer = TasteRankStatisticalScorer()
        val bd = scorer.score(withUnknowns, profile, TasteRankRequest(), mapOf("genre.fantasy" to 1f), emptySet())
        assertEquals(0f, bd.negativePenalty)
        assertTrue(bd.longTermAffinity > 0f)
    }

    @Test
    fun `hierarchical deduplication prevents parent-child and correlated tag inflation`() {
        val dedup = HierarchicalTaxonomyDeduplicator()
        val obs = listOf(
            obs("theme.kingdom_building", TaxonomyDimension.NARRATIVE_THEME, 0.90f, 0.90f),
            obs("theme.political_intrigue", TaxonomyDimension.NARRATIVE_THEME, 0.90f, 0.90f),
            obs("theme.strategic_conflict", TaxonomyDimension.NARRATIVE_THEME, 0.90f, 0.90f),
            obs("theme.leadership", TaxonomyDimension.NARRATIVE_THEME, 0.90f, 0.90f),
        )
        val signals = dedup.deduplicate(obs)
        val parentSig = signals.first { it.featureId == "theme.political_intrigue" }
        assertTrue(parentSig.wasParentAttenuated)
        assertTrue(parentSig.clusterSize >= 2)
        assertTrue(parentSig.normalizedWeight < 0.35f)
        assertTrue(
            signals.sumOf { it.normalizedWeight.toDouble() } <=
                HierarchicalTaxonomyDeduplicator.MAX_EFFECTIVE_CANDIDATE_MASS + 1e-4,
        )
    }

    @Test
    fun `rich 30-feature anime does not automatically beat sparse 3-feature exact match`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp("theme.political_intrigue", TaxonomyDimension.NARRATIVE_THEME, 0.92f, 0.92f),
                fp("genre.drama", TaxonomyDimension.GENRE, 0.80f, 0.90f),
            ),
        )
        val sparseMatch = candidate(
            "anilist:1",
            "Sparse Exact",
            features = listOf("theme.political_intrigue" to 0.95f, "genre.drama" to 0.85f),
            score = 0.80f,
        )
        val tagBloated = candidate(
            "anilist:2",
            "Tag Bloated",
            features = listOf("theme.political_intrigue" to 0.60f) +
                (1..20).map { i -> "story.f$i" to 0.65f },
            score = 0.80f,
        )

        val res = engine.rank(listOf(tagBloated, sparseMatch), profile)
        assertEquals("anilist:1", res.ranked.first().candidate.content.canonicalAnimeKey)
    }

    @Test
    fun `conditional preference refiner bounds sparse 2-anime hypothesis and avoids constituent duplication`() {
        val refiner = ConditionalPreferenceRefiner()
        val indiv = mapOf(
            "genre.romance" to fp("genre.romance", TaxonomyDimension.GENRE, 0.80f, 0.90f),
            "tone.dark_serious" to fp("tone.dark_serious", TaxonomyDimension.TONE_MOOD, 0.70f, 0.90f),
        )
        val cp = ConditionalPreference(
            conditionId = "cond:genre.romance+tone.dark_serious",
            featureIds = listOf("genre.romance", "tone.dark_serious"),
            displayName = "Romance + Dark",
            affinity = 0.90f,
            interactionLift = 0.50f,
            confidence = 0.80f,
            confidenceCategory = ConfidenceCategory.LOW,
            positiveEvidenceMass = 2.0f,
            negativeEvidenceMass = 0f,
            effectiveIndependentEvidenceCount = 2.0f,
            distinctAnimeCount = 2,
            contradictionLevel = 0f,
            latestObservedUtcMs = nowMs,
            explanation = TastePreferenceExplanation("cond", ContentLevel.ANIME, "test"),
        )
        val eval = refiner.evaluateCandidateConditionals(
            candidateFeatureWeights = mapOf("genre.romance" to 0.8f, "tone.dark_serious" to 0.8f),
            conditionalPreferences = mapOf(cp.conditionId to cp),
            individualPreferences = indiv,
            totalExposedAnimeCount = 15,
        )
        assertTrue(eval.matches.isNotEmpty())
        assertTrue(eval.matches.first().isLowSampleHypothesis)
        assertTrue(eval.matches.first().refinedConfidence <= ConditionalPreferenceRefiner.MAX_TWO_ANIME_CONFIDENCE)
        assertTrue(eval.totalResidualBonus in -0.22f..0.22f)
    }

    @Test
    fun `cross-genre narrative matching and character-specific preferences work accurately`() {
        val profile = profileWithFeatures(
            features = listOf(fp("theme.political_intrigue", TaxonomyDimension.NARRATIVE_THEME, 0.90f, 0.90f)),
            chars = mapOf(
                "char:reinhard" to CharacterPreference(
                    characterId = "char:reinhard",
                    canonicalAnimeKey = "anilist:820",
                    characterName = "Reinhard",
                    role = CharacterRole.PROTAGONIST,
                    archetypes = listOf("tactician"),
                    status = PreferenceStatus.STRONG_POSITIVE,
                    affinity = 0.90f,
                    confidence = 0.85f,
                    confidenceCategory = ConfidenceCategory.HIGH,
                    positiveEvidenceMass = 2.0f,
                    negativeEvidenceMass = 0f,
                    contradictionLevel = 0f,
                    explanation = TastePreferenceExplanation("char:reinhard", ContentLevel.CHARACTER, "liked"),
                ),
            ),
        )
        val crossGenreFantasy = candidate(
            "anilist:1",
            "Fantasy Politics",
            features = listOf("genre.fantasy" to 0.6f, "theme.political_intrigue" to 0.95f),
            characterIds = listOf("char:reinhard"),
            score = 0.78f,
        )
        val genericSciFi = candidate(
            "anilist:2",
            "Generic Sci-Fi",
            features = listOf("genre.sci_fi" to 0.8f),
            score = 0.82f,
        )

        val res = engine.rank(listOf(genericSciFi, crossGenreFantasy), profile)
        assertEquals("anilist:1", res.ranked.first().candidate.content.canonicalAnimeKey)
        assertTrue(res.ranked.first().breakdown.characterCompatibility > 0f)
    }

    @Test
    fun `distinct seasons movies ovas and remakes are preserved while clones are deduplicated`() {
        val profile = profileWithFeatures(features = listOf(fp("genre.action", TaxonomyDimension.GENRE, 0.85f, 0.85f)))
        val s1 =
            candidate(
                "anilist:100",
                "Titan Saga",
                features = listOf("genre.action" to 0.9f),
                format = "TV",
                seasonOrdinal = 1,
                adaptation = SeasonAdaptationType.TV,
                anilistId = 100,
            )
        val s1Clone =
            candidate(
                "anilist:100",
                "Titan Saga (Clone)",
                features = listOf("genre.action" to 0.9f),
                format = "TV",
                seasonOrdinal = 1,
                adaptation = SeasonAdaptationType.TV,
                anilistId = 100,
            )
        val movie =
            candidate(
                "anilist:101",
                "Titan Saga: Movie",
                features = listOf("genre.action" to 0.9f),
                format = "MOVIE",
                adaptation = SeasonAdaptationType.MOVIE,
                anilistId = 101,
            )
        val ova =
            candidate(
                "anilist:102",
                "Titan Saga OVA",
                features = listOf("genre.action" to 0.9f),
                format = "OVA",
                adaptation = SeasonAdaptationType.OVA,
                anilistId = 102,
            )
        val remake =
            candidate(
                "anilist:103",
                "Titan Saga Brotherhood",
                features = listOf("genre.action" to 0.9f),
                format = "TV",
                adaptation = SeasonAdaptationType.REMAKE,
                anilistId = 103,
            )

        val res = engine.rank(
            listOf(s1, s1Clone, movie, ova, remake),
            profile,
            TasteRankRequest(maxPerFranchise = 5, limit = 10),
        )
        assertEquals(4, res.ranked.size)
        assertEquals(
            setOf("anilist:100", "anilist:101", "anilist:102", "anilist:103"),
            res.ranked.map {
                it.candidate.content.canonicalAnimeKey
            }.toSet(),
        )
    }

    @Test
    fun `mmr reranking limits franchise concentration without forcing irrelevant picks`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp("genre.action", TaxonomyDimension.GENRE, 0.90f, 0.90f),
                fp("genre.mystery", TaxonomyDimension.GENRE, 0.85f, 0.85f),
            ),
        )
        val f1a =
            candidate(
                "anilist:1",
                "Hero Chronicles",
                features = listOf("genre.action" to 0.9f),
                score = 0.90f,
                anilistId = 1,
            )
        val f1b =
            candidate(
                "anilist:2",
                "Hero Chronicles Movie",
                features = listOf("genre.action" to 0.9f),
                format = "MOVIE",
                score = 0.89f,
                anilistId = 2,
            )
        val mystery =
            candidate(
                "anilist:3",
                "Detective Case",
                features = listOf("genre.mystery" to 0.9f),
                score = 0.82f,
                anilistId = 3,
            )
        val irrelevant =
            candidate(
                "anilist:4",
                "Unrelated Idol",
                features = listOf("genre.music" to 0.9f),
                score = 0.50f,
                anilistId = 4,
            )

        val res = engine.rank(
            listOf(f1a, f1b, mystery, irrelevant),
            profile,
            TasteRankRequest(maxPerFranchise = 1, limit = 3),
        )
        assertEquals("anilist:1", res.ranked[0].candidate.content.canonicalAnimeKey)
        assertEquals("anilist:3", res.ranked[1].candidate.content.canonicalAnimeKey)
    }

    @Test
    fun `completed anime are excluded from personalized discoveries but eligible for rewatch suggestions`() {
        val profile = profileWithFeatures(features = listOf(fp("genre.drama", TaxonomyDimension.GENRE, 0.85f, 0.90f)))
        val completed =
            candidate(
                "anilist:1",
                "Completed Drama",
                features = listOf("genre.drama" to 0.9f),
                isCompleted = true,
                isFavorite = true,
                isRewatched = true,
                isInLibrary = true,
            )
        val planned =
            candidate(
                "anilist:2",
                "Planned Drama",
                features = listOf("genre.drama" to 0.9f),
                watchStatus = CandidateWatchStatus.IN_LIBRARY_PLANNED,
                isInLibrary = true,
            )

        val discovery = engine.rank(
            listOf(completed, planned),
            profile,
            TasteRankRequest(context = RecommendationContext.PERSONALIZED_DISCOVERY),
        )
        assertTrue(discovery.ranked.isEmpty())

        val plannedRes = engine.rank(
            listOf(completed, planned),
            profile,
            TasteRankRequest(context = RecommendationContext.PLANNED_LIBRARY),
        )
        assertEquals(listOf("anilist:2"), plannedRes.ranked.map { it.candidate.content.canonicalAnimeKey })

        val rewatchRes = engine.rank(
            listOf(completed, planned),
            profile,
            TasteRankRequest(context = RecommendationContext.REWATCH_SUGGESTIONS),
        )
        assertEquals(listOf("anilist:1"), rewatchRes.ranked.map { it.candidate.content.canonicalAnimeKey })
    }

    @Test
    fun `technical failure and missing scene metadata are never penalized or fabricated`() {
        val profile = profileWithFeatures(features = listOf(fp("genre.sci_fi", TaxonomyDimension.GENRE, 0.85f, 0.90f)))
        val failedTech =
            candidate(
                "anilist:1",
                "Sci-Fi Stream Error",
                features = listOf("genre.sci_fi" to 0.9f),
                hasTechFailOnly = true,
            )
        val res = engine.rank(listOf(failedTech), profile)
        assertEquals(1, res.ranked.size)
        assertEquals(0f, res.ranked.first().breakdown.negativePenalty)
        assertTrue(res.ranked.first().breakdown.metadataLimitations.any { it.contains("scene", ignoreCase = true) })
    }

    @Test
    fun `deterministic ranking yields identical results across runs`() {
        val profile = profileWithFeatures(features = listOf(fp("genre.fantasy", TaxonomyDimension.GENRE, 0.85f, 0.90f)))
        val pool = (1..20).map { i ->
            candidate(
                "anilist:$i",
                "Show $i",
                features = listOf("genre.fantasy" to (0.5f + (i % 5) * 0.1f)),
                score = 0.7f,
            )
        }
        val r1 = engine.rank(pool, profile)
        val r2 = engine.rank(pool.reversed(), profile)
        assertEquals(
            r1.ranked.map { it.candidate.content.canonicalAnimeKey },
            r2.ranked.map { it.candidate.content.canonicalAnimeKey },
        )
    }

    @Test
    fun `ml feature schema validation rejects corrupt tampered and insufficient genuine models`() {
        val profile = profileWithFeatures(features = listOf(fp("genre.action", TaxonomyDimension.GENRE, 0.80f, 0.85f)))
        val c1 = candidate("anilist:1", "Action One", features = listOf("genre.action" to 0.9f))
        val scorer = TasteRankStatisticalScorer()
        val bd = scorer.score(c1, profile, TasteRankRequest(), mapOf("genre.action" to 1f), emptySet())
        val feat = TasteRankFeatureSchemaV1.extract(c1, bd, profile, TasteRankRequest())
        assertEquals(TasteRankFeatureSchemaV1.FEATURE_DIM, feat.size)
        assertFalse(feat.any { it.isNaN() || it.isInfinite() })

        // Corrupt JSON fails cleanly
        assertTrue(ModelArtifactValidator.decodeAndValidate("{bad json") is ArtifactValidationResult.Invalid)

        // Tampered checksum rejected
        val weights = List(TasteRankFeatureSchemaV1.FEATURE_DIM) { 0.01f }
        val biases = listOf(0.0f)
        val checksum = SerializedModelArtifact.computeChecksum(
            "LINEAR",
            "m1",
            TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION,
            TasteRankFeatureSchemaV1.SCHEMA_HASH,
            TasteRankFeatureSchemaV1.FEATURE_DIM,
            0,
            weights,
            biases,
        )
        val validArtifact = SerializedModelArtifact(
            modelKind = "LINEAR",
            modelId = "m1",
            schemaVersion = TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION,
            schemaHash = TasteRankFeatureSchemaV1.SCHEMA_HASH,
            inputDim = TasteRankFeatureSchemaV1.FEATURE_DIM,
            weights = weights,
            biases = biases,
            checksumSha256 = checksum,
            genuineLabelCount = 200,
            holdoutNdcgGain = 0.03f,
            holdoutPairwiseGain = 0.04f,
            isValidatedForProduction = true,
        )
        assertTrue(
            ModelArtifactValidator.validate(
                validArtifact,
                requireProductionGate = true,
            ) is ArtifactValidationResult.Valid,
        )
        assertTrue(
            ModelArtifactValidator.validate(
                validArtifact.copy(checksumSha256 = "tampered"),
            ) is ArtifactValidationResult.Invalid,
        )
        assertTrue(
            ModelArtifactValidator.validate(validArtifact.copy(schemaVersion = 99)) is ArtifactValidationResult.Invalid,
        )
        assertTrue(
            ModelArtifactValidator.validate(
                validArtifact.copy(genuineLabelCount = 10),
            ) is ArtifactValidationResult.Invalid,
        )

        // Engine safely falls back to statistical when corrupt/unvalidated artifact supplied
        val fallbackRes = engine.rank(
            listOf(c1),
            profile,
            engineMode = TasteRankEngineMode.TASTERANK_LEARNED,
            modelArtifact = validArtifact.copy(genuineLabelCount = 0),
        )
        assertFalse(fallbackRes.mlModelActive)
        assertNotNull(fallbackRes.fallbackReason)
        assertEquals(1, fallbackRes.ranked.size)
    }

    @Test
    fun `offline trainer refuses synthetic production activation and runs chronological evaluation`() {
        val trainer = TasteRankOfflineTrainer()
        val syntheticOnly = (0 until 60).map { idx ->
            val pos = idx % 2 == 0
            val f = FloatArray(TasteRankFeatureSchemaV1.FEATURE_DIM)
            f[0] = if (pos) 0.7f else 0.3f
            f[1] = if (pos) 0.6f else -0.4f
            LabeledRankingExample(
                queryId = "q:${idx / 4}",
                canonicalAnimeKey = "anilist:$idx",
                features = f,
                statisticalScore = f[0],
                relevanceLabel = if (pos) 1f else 0f,
                timestampUtcMs = 1_000_000L + idx * 1_000L,
                provenance = LabelProvenanceKind.HEURISTIC_OR_SYNTHETIC,
            )
        }
        val audit = trainer.auditLabels(syntheticOnly)
        assertEquals(0, audit.genuineUsableCount)
        assertFalse(audit.sufficientForLinear)

        // Production mode refuses synthetic labels
        val prodOutcome = trainer.trainChronological(syntheticOnly, allowTestOnlyTraining = false)
        assertFalse(prodOutcome.trained)
        assertFalse(prodOutcome.activatedForProduction)

        // Test-only training runs deterministic chronological split and produces valid test fixture
        val testOutcome = trainer.trainChronological(syntheticOnly, allowTestOnlyTraining = true)
        assertTrue(testOutcome.trained)
        assertFalse(testOutcome.activatedForProduction)
        assertNotNull(testOutcome.artifact)

        // Verify CompactMlpRankerModel forward pass is bounded and finite
        val mlp = CompactMlpRankerModel(
            modelId = "test-mlp",
            inputDim = TasteRankFeatureSchemaV1.FEATURE_DIM,
            hiddenDim = 32,
            w1 = FloatArray(TasteRankFeatureSchemaV1.FEATURE_DIM * 32) { 0.01f },
            b1 = FloatArray(32) { 0f },
            w2 = FloatArray(32) { 0.02f },
            b2 = 0f,
        )
        val out = mlp.predictResidual(FloatArray(TasteRankFeatureSchemaV1.FEATURE_DIM) { 0.5f })
        assertTrue(out in -1f..1f)
    }

    @Test
    fun `deep residual mlp forward pass is finite bounded nan-safe and has over 15k params`() {
        val dim = TasteRankFeatureSchemaV1.FEATURE_DIM
        val dims = DeepResidualMlpRankerModel.DEFAULT_HIDDEN_DIMS
        val d1 = dims[0]
        val d2 = dims[1]
        val d3 = dims[2]
        val model = DeepResidualMlpRankerModel(
            modelId = "test-deep-mlp",
            inputDim = dim,
            hiddenDims = dims,
            w1 = FloatArray(dim * d1) { 0.02f },
            b1 = FloatArray(d1) { 0f },
            g1 = FloatArray(d1) { 1f },
            w2 = FloatArray(d1 * d2) { 0.02f },
            b2 = FloatArray(d2) { 0f },
            g2 = FloatArray(d2) { 1f },
            w3 = FloatArray(d2 * d3) { 0.02f },
            b3 = FloatArray(d3) { 0f },
            g3 = FloatArray(d3) { 1f },
            w4 = FloatArray(d3) { 0.05f },
            b4 = 0.01f,
            wSkip = FloatArray(dim) { 0.01f },
        )
        assertTrue(model.parameterCount > 15_000, "Expected >15000 params, got ${model.parameterCount}")

        val validInput = FloatArray(dim) { idx -> if (idx % 2 == 0) 0.7f else -0.3f }
        val out = model.predictResidual(validInput)
        assertTrue(out.isFinite())
        assertTrue(out in -1f..1f)

        val nanInput = validInput.copyOf().also { it[5] = Float.NaN }
        assertEquals(0f, model.predictResidual(nanInput))

        val infInput = validInput.copyOf().also { it[10] = Float.POSITIVE_INFINITY }
        assertEquals(0f, model.predictResidual(infInput))

        val badWeightModel = DeepResidualMlpRankerModel(
            modelId = "nan-weight",
            inputDim = dim,
            hiddenDims = dims,
            w1 = FloatArray(dim * d1) { 0.01f }.also { it[0] = Float.NaN },
            b1 = FloatArray(d1),
            g1 = FloatArray(d1) { 1f },
            w2 = FloatArray(d1 * d2) { 0.01f },
            b2 = FloatArray(d2),
            g2 = FloatArray(d2) { 1f },
            w3 = FloatArray(d2 * d3) { 0.01f },
            b3 = FloatArray(d3),
            g3 = FloatArray(d3) { 1f },
            w4 = FloatArray(d3) { 0.01f },
            b4 = 0f,
            wSkip = FloatArray(dim) { 0.01f },
        )
        assertEquals(0f, badWeightModel.predictResidual(validInput))
    }

    @Test
    fun `creator and studio affinity boosts matched studio and triggers explanation`() {
        val profile = profileWithFeatures(
            features = listOf(fp("genre.action", TaxonomyDimension.GENRE, 0.80f, 0.85f)),
            explicit = ExplicitTastePreferences(favoriteAnimeKeys = setOf("anilist:1")),
        )
        val fav = candidate(
            "anilist:1",
            "Fav Show",
            features = listOf("genre.action" to 0.9f),
            studios = listOf("MAPPA"),
            isFavorite = true,
            isInLibrary = true,
            isCompleted = true,
        )
        val matchedStudio = candidate(
            "anilist:2",
            "MAPPA Discovery",
            features = listOf("genre.action" to 0.9f),
            studios = listOf("mappa"),
            score = 0.80f,
        )
        val otherStudio = candidate(
            "anilist:3",
            "Other Studio Discovery",
            features = listOf("genre.action" to 0.9f),
            studios = listOf("Generic Studio"),
            score = 0.80f,
        )
        val res = engine.rank(listOf(fav, otherStudio, matchedStudio), profile, TasteRankRequest(limit = 5))
        assertEquals("anilist:2", res.ranked.first().candidate.content.canonicalAnimeKey)
        assertTrue(res.ranked[0].breakdown.statisticalScore > res.ranked[1].breakdown.statisticalScore)
        assertTrue(res.ranked[0].breakdown.positiveMatches.any { it.equals("mappa", ignoreCase = true) })
        assertEquals("studio_affinity", res.ranked[0].explanation.primaryReasonTag)
        assertEquals("From a creator or studio you've enjoyed.", res.ranked[0].explanation.summary)
        assertFalse(res.ranked[0].explanation.summary.contains("Cinematic Noir", ignoreCase = true))

        // Generic/blank studio names are ignored
        assertEquals(null, TasteRankStatisticalScorer.normalizeStudioName("   "))
        assertEquals(null, TasteRankStatisticalScorer.normalizeStudioName("unknown"))
        assertEquals(null, TasteRankStatisticalScorer.normalizeStudioName("Studio"))
    }

    @Test
    fun `recentShownCounts escalates impression fatigue penalty smoothly`() {
        val profile = profileWithFeatures(
            features = listOf(fp("genre.action", TaxonomyDimension.GENRE, 0.85f, 0.90f)),
        )
        val c = candidate("anilist:1", "Action One", features = listOf("genre.action" to 0.9f), score = 0.80f)
        val scorer = TasteRankStatisticalScorer()
        val s0 = scorer.score(c, profile, TasteRankRequest(), emptyMap(), emptySet()).statisticalScore
        val s1 = scorer.score(
            c,
            profile,
            TasteRankRequest(),
            emptyMap(),
            emptySet(),
            recentShownCounts = mapOf("anilist:1" to 1),
        ).statisticalScore
        val s2 = scorer.score(
            c,
            profile,
            TasteRankRequest(),
            emptyMap(),
            emptySet(),
            recentShownCounts = mapOf("anilist:1" to 2),
        ).statisticalScore
        val s4 = scorer.score(
            c,
            profile,
            TasteRankRequest(),
            emptyMap(),
            emptySet(),
            recentShownCounts = mapOf("anilist:1" to 4),
        ).statisticalScore
        val s9 = scorer.score(
            c,
            profile,
            TasteRankRequest(),
            emptyMap(),
            emptySet(),
            recentShownCounts = mapOf("anilist:1" to 9),
        ).statisticalScore

        assertEquals(0.04f, s0 - s1, 1e-4f)
        assertEquals(0.09f, s0 - s2, 1e-4f)
        assertEquals(0.18f, s0 - s4, 1e-4f)
        assertEquals(s4, s9, 1e-4f)
    }

    @Test
    fun `mmr reranking damps repeated primary studio for varied top picks`() {
        val profile = profileWithFeatures(
            features = listOf(fp("genre.action", TaxonomyDimension.GENRE, 0.85f, 0.90f)),
        )
        val m1 = candidate(
            "anilist:1",
            "Alpha",
            features = listOf("genre.action" to 0.9f),
            studios = listOf("MAPPA"),
            score = 0.82f,
        )
        val m2 = candidate(
            "anilist:2",
            "Beta",
            features = listOf("genre.action" to 0.9f),
            studios = listOf("MAPPA"),
            score = 0.81f,
        )
        val m3 = candidate(
            "anilist:3",
            "Gamma",
            features = listOf("genre.action" to 0.9f),
            studios = listOf("MAPPA"),
            score = 0.80f,
        )
        val alt = candidate(
            "anilist:4",
            "Delta",
            features = listOf("genre.action" to 0.9f),
            studios = listOf("Wit Studio"),
            score = 0.78f,
        )
        val res = engine.rank(listOf(m1, m2, m3, alt), profile, TasteRankRequest(limit = 3))
        assertEquals("anilist:1", res.ranked[0].candidate.content.canonicalAnimeKey)
        assertEquals("anilist:4", res.ranked[1].candidate.content.canonicalAnimeKey)
    }

    @Test
    fun `deep mlp artifact round-trips checksum and rejects tampering`() {
        val dim = TasteRankFeatureSchemaV1.FEATURE_DIM
        val dims = DeepResidualMlpRankerModel.DEFAULT_HIDDEN_DIMS
        val d1 = dims[0]
        val d2 = dims[1]
        val d3 = dims[2]
        val model = DeepResidualMlpRankerModel(
            modelId = "deep-rt-v1",
            inputDim = dim,
            hiddenDims = dims,
            w1 = FloatArray(dim * d1) { ((it % 7) - 3) * 0.01f },
            b1 = FloatArray(d1) { 0f },
            g1 = FloatArray(d1) { 1f },
            w2 = FloatArray(d1 * d2) { ((it % 5) - 2) * 0.01f },
            b2 = FloatArray(d2) { 0f },
            g2 = FloatArray(d2) { 1f },
            w3 = FloatArray(d2 * d3) { ((it % 3) - 1) * 0.01f },
            b3 = FloatArray(d3) { 0f },
            g3 = FloatArray(d3) { 1f },
            w4 = FloatArray(d3) { 0.03f },
            b4 = 0.02f,
            wSkip = FloatArray(dim) { 0.01f },
        )
        val wList = DeepResidualMlpRankerModel.packWeights(model)
        val bList = DeepResidualMlpRankerModel.packBiases(model)
        val checksum = SerializedModelArtifact.computeChecksum(
            modelKind = DeepResidualMlpRankerModel.MODEL_KIND,
            modelId = model.modelId,
            schemaVersion = model.schemaVersion,
            schemaHash = model.schemaHash,
            inputDim = dim,
            hiddenDim = d1,
            weights = wList,
            biases = bList,
            hiddenDims = dims,
        )
        val artifact = SerializedModelArtifact(
            modelKind = DeepResidualMlpRankerModel.MODEL_KIND,
            modelId = model.modelId,
            schemaVersion = model.schemaVersion,
            schemaHash = model.schemaHash,
            inputDim = dim,
            hiddenDim = d1,
            hiddenDims = dims,
            weights = wList,
            biases = bList,
            checksumSha256 = checksum,
            genuineLabelCount = ModelArtifactValidator.MIN_GENUINE_SAMPLES_DEEP_MLP,
            holdoutNdcgGain = 0.04f,
            holdoutPairwiseGain = 0.05f,
            isValidatedForProduction = true,
        )

        val encoded = ModelArtifactValidator.encode(artifact)
        val decoded = ModelArtifactValidator.decodeAndValidate(encoded, requireProductionGate = true)
        assertTrue(decoded is ArtifactValidationResult.Valid)
        val restored = (decoded as ArtifactValidationResult.Valid).model as DeepResidualMlpRankerModel
        val probe = FloatArray(dim) { (it % 11) / 10f - 0.5f }
        assertEquals(model.predictResidual(probe), restored.predictResidual(probe), 1e-4f)

        // Tampering checksum, weights, hiddenDims, or insufficient genuine samples rejected
        assertTrue(
            ModelArtifactValidator.validate(artifact.copy(checksumSha256 = "bad")) is ArtifactValidationResult.Invalid,
        )
        val tamperedWeights = wList.toMutableList().also { it[0] = it[0] + 0.5f }
        assertTrue(
            ModelArtifactValidator.validate(
                artifact.copy(weights = tamperedWeights),
            ) is ArtifactValidationResult.Invalid,
        )
        assertTrue(
            ModelArtifactValidator.validate(
                artifact.copy(hiddenDims = listOf(64, 64, 32)),
            ) is ArtifactValidationResult.Invalid,
        )
        assertTrue(
            ModelArtifactValidator.validate(
                artifact.copy(genuineLabelCount = ModelArtifactValidator.MIN_GENUINE_SAMPLES_DEEP_MLP - 1),
                requireProductionGate = true,
            ) is ArtifactValidationResult.Invalid,
        )
    }

    @Test
    fun `deep residual trainer improves non-linear ranking and enforces provenance gates`() {
        val trainer = TasteRankOfflineTrainer()
        // Non-linear XOR-like ranking task: label=1 when (f1 * f2 > 0), label=0 otherwise
        // Linear models cannot separate XOR; DeepResidualMlpRankerModel learns the interaction cleanly.
        val examples = (0 until 240).map { idx ->
            val f = FloatArray(TasteRankFeatureSchemaV1.FEATURE_DIM)
            val s1 = if ((idx % 4) in setOf(0, 1)) 1f else -1f
            val s2 = if ((idx % 4) in setOf(0, 2)) 1f else -1f
            f[0] = 0.5f
            f[1] = s1 * 0.9f
            f[2] = s2 * 0.9f
            val pos = (s1 * s2) > 0f
            LabeledRankingExample(
                queryId = "q:${idx / 8}",
                canonicalAnimeKey = "anilist:$idx",
                features = f,
                statisticalScore = 0.5f,
                relevanceLabel = if (pos) 1f else 0f,
                timestampUtcMs = 1_700_000_000_000L + idx * 60_000L,
                provenance = LabelProvenanceKind.HEURISTIC_OR_SYNTHETIC,
            )
        }

        // Production mode strictly refuses synthetic labels
        val prodRefused = trainer.trainChronological(
            examples = examples,
            allowTestOnlyTraining = false,
            preferDeepMlpIfEligible = true,
        )
        assertFalse(prodRefused.trained)
        assertFalse(prodRefused.activatedForProduction)

        // Insufficient genuine sample count (<200) does not activate DEEP_MLP
        val fewGenuine = examples.take(150).map {
            it.copy(provenance = LabelProvenanceKind.HIGH_CONFIDENCE_BEHAVIOURAL_OUTCOME)
        }
        val audit = trainer.auditLabels(fewGenuine)
        assertEquals(150, audit.genuineUsableCount)
        val fewRes = trainer.trainChronological(
            examples = fewGenuine,
            allowTestOnlyTraining = false,
            preferDeepMlpIfEligible = true,
        )
        assertNotEquals(DeepResidualMlpRankerModel.MODEL_KIND, fewRes.modelKind)

        // Test-only training on non-linear task selects DEEP_MLP and beats uninformative statistical baseline
        val testRes = trainer.trainChronological(
            examples = examples,
            allowTestOnlyTraining = true,
            preferDeepMlpIfEligible = true,
        )
        assertTrue(testRes.trained)
        assertFalse(testRes.activatedForProduction)
        assertEquals(DeepResidualMlpRankerModel.MODEL_KIND, testRes.modelKind)
        assertTrue(
            testRes.candidateHoldoutNdcg > testRes.baselineHoldoutNdcg,
            "Expected NDCG gain, base=${testRes.baselineHoldoutNdcg}, cand=${testRes.candidateHoldoutNdcg}",
        )
        assertTrue(
            testRes.candidateHoldoutPairwiseAcc > testRes.baselineHoldoutPairwiseAcc,
            "Expected PairAcc gain, base=${testRes.baselineHoldoutPairwiseAcc}, " +
                "cand=${testRes.candidateHoldoutPairwiseAcc}",
        )
        assertNotNull(testRes.artifact)
        assertTrue(
            ModelArtifactValidator.validate(
                testRes.artifact!!,
                requireProductionGate = false,
            ) is ArtifactValidationResult.Valid,
        )
    }

    @Test
    fun `evaluator compares baselines and ablations without treating unobserved as negative`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp("theme.political_intrigue", TaxonomyDimension.NARRATIVE_THEME, 0.90f, 0.92f),
                fp("genre.drama", TaxonomyDimension.GENRE, 0.70f, 0.85f),
                fp("genre.horror", TaxonomyDimension.GENRE, -0.80f, 0.90f, status = PreferenceStatus.STRONG_NEGATIVE),
            ),
            explicit = ExplicitTastePreferences(hardExcludedFeatureIds = setOf("genre.horror")),
        )
        val pos = candidate(
            "anilist:1",
            "Politics Drama",
            features = listOf(
                "theme.political_intrigue" to 0.95f,
                "genre.drama" to 0.85f,
            ),
            score = 0.76f,
        )
        val unobs = candidate("anilist:2", "Action Popular", features = listOf("genre.action" to 0.90f), score = 0.95f)
        val neg = candidate("anilist:3", "Horror Popular", features = listOf("genre.horror" to 0.95f), score = 0.98f)

        val scenario = TasteRankEvalScenario(
            id = "sc1",
            profile = profile,
            candidates = listOf(neg, unobs, pos),
            request = TasteRankRequest(limit = 3),
            relevantPositiveKeys = setOf("anilist:1"),
            judgedNegativeKeys = setOf("anilist:3"),
        )
        val report = TasteRankEvaluator(engine).evaluateSuite(listOf(scenario), k = 2)
        val popMetrics = report.baselineComparisons.first { it.methodName == "popularity_baseline" }
        val trMetrics = report.baselineComparisons.first { it.methodName == "tasterank_statistical_full" }

        assertEquals(1.0f, trMetrics.explicitComplianceRate)
        assertTrue(trMetrics.ndcgAtK >= popMetrics.ndcgAtK)
        assertTrue(trMetrics.pairwiseAccuracy >= popMetrics.pairwiseAccuracy)
        assertEquals(10, report.ablationComparisons.size)
    }

    @Test
    fun `explanation audit prevents misattribution of dislikes and unknown overlap`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp("genre.drama", TaxonomyDimension.GENRE, 0.85f, 0.90f),
            ),
            explicit = ExplicitTastePreferences(
                preferredFeatureIds = setOf("theme.time_manipulation"),
                dislikedFeatureIds = setOf("genre.action"),
            ),
        )
        // Candidate has disliked Action + unknown Sci-Fi, no positive inferred match
        val dislikedOverlap = candidate(
            "anilist:901",
            "Action Sci-Fi",
            features = listOf("genre.action" to 0.90f, "genre.sci_fi" to 0.80f),
            score = 0.88f,
        )
        val resDisliked = engine.rank(listOf(dislikedOverlap), profile).ranked.single()
        assertFalse(resDisliked.explanation.summary.contains("explicit preference", ignoreCase = true))
        assertFalse(resDisliked.explanation.summary.contains("Balanced pick", ignoreCase = true))
        assertTrue(resDisliked.explanation.isSpoilerSafe)

        // Candidate has explicit preferred feature not yet in inferred profile + unrelated inferred Drama
        val explicitCandidate = candidate(
            "anilist:902",
            "Time Drama",
            features = listOf("theme.time_manipulation" to 0.90f, "genre.drama" to 0.70f),
            score = 0.80f,
        )
        val resExplicit = engine.rank(listOf(explicitCandidate), profile).ranked.single()
        assertEquals("explicit_match", resExplicit.explanation.primaryReasonTag)
        assertTrue(resExplicit.explanation.summary.contains("Time Manipulation"))
    }

    @Test
    fun `confidence calculation does not double penalize known coverage`() {
        val profile = profileWithFeatures(
            features = listOf(
                fp("genre.drama", TaxonomyDimension.GENRE, 0.85f, 0.92f),
            ),
        )
        val halfKnown = candidate(
            "anilist:903",
            "Half Known",
            features = listOf("genre.drama" to 0.90f, "theme.economics_trade" to 0.80f),
            score = 0.82f,
        )
        val bd = TasteRankStatisticalScorer().score(
            candidate = halfKnown,
            profile = profile,
            request = TasteRankRequest(),
            positiveProfileL2 = mapOf("genre.drama" to 1f),
            libraryFranchiseRoots = emptySet(),
        )
        assertTrue(bd.overallConfidence >= 0.35f)
        assertTrue(bd.confidenceLimitations.none { it.contains("Low preference confidence") })
    }

    @Test
    fun `phase 1f multi-scenario evaluation and ablation study`() {
        val scenarios = listOf(
            // Scenario 1: Narrative + conditional match vs popular horror/action
            TasteRankEvalScenario(
                id = "narrative_and_conditional",
                profile = profileWithFeatures(
                    features = listOf(
                        fp("theme.political_intrigue", TaxonomyDimension.NARRATIVE_THEME, 0.90f, 0.92f),
                        fp("genre.drama", TaxonomyDimension.GENRE, 0.72f, 0.85f),
                        fp(
                            "genre.horror",
                            TaxonomyDimension.GENRE,
                            -0.85f,
                            0.90f,
                            status = PreferenceStatus.STRONG_NEGATIVE,
                        ),
                    ),
                    explicit = ExplicitTastePreferences(hardExcludedFeatureIds = setOf("genre.horror")),
                ).copy(
                    conditionalPreferences = mapOf(
                        "cond:theme.political_intrigue+genre.drama" to ConditionalPreference(
                            conditionId = "cond:theme.political_intrigue+genre.drama",
                            featureIds = listOf("theme.political_intrigue", "genre.drama"),
                            displayName = "Political Intrigue + Drama",
                            affinity = 0.95f,
                            interactionLift = 0.35f,
                            confidence = 0.85f,
                            confidenceCategory = ConfidenceCategory.HIGH,
                            positiveEvidenceMass = 4f,
                            negativeEvidenceMass = 0f,
                            effectiveIndependentEvidenceCount = 4f,
                            distinctAnimeCount = 4,
                            contradictionLevel = 0f,
                            latestObservedUtcMs = nowMs,
                            explanation = TastePreferenceExplanation("cond", ContentLevel.ANIME, "test"),
                        ),
                    ),
                ),
                candidates = listOf(
                    candidate(
                        "anilist:11",
                        "Court Tactics",
                        features = listOf(
                            "theme.political_intrigue" to 0.92f,
                            "genre.drama" to 0.88f,
                        ),
                        score = 0.78f,
                    ),
                    candidate(
                        "anilist:12",
                        "Sports Star",
                        features = listOf(
                            "genre.sports" to 0.90f,
                            "genre.action" to 0.85f,
                        ),
                        score = 0.94f,
                    ),
                    candidate(
                        "anilist:13",
                        "Nightmare Gore",
                        features = listOf("genre.horror" to 0.95f),
                        score = 0.97f,
                    ),
                    candidate(
                        "anilist:14",
                        "Drama Slice",
                        features = listOf(
                            "genre.drama" to 0.75f,
                            "genre.slice_of_life" to 0.70f,
                        ),
                        score = 0.75f,
                    ),
                ),
                request = TasteRankRequest(limit = 4),
                relevantPositiveKeys = setOf("anilist:11", "anilist:14"),
                judgedNegativeKeys = setOf("anilist:13"),
                legacyOrderKeys = listOf("anilist:13", "anilist:12", "anilist:11", "anilist:14"),
            ),
            // Scenario 2: Recent interest shift vs long-term
            TasteRankEvalScenario(
                id = "recent_interest_shift",
                profile = profileWithFeatures(
                    features = listOf(
                        fp(
                            "genre.sci_fi",
                            TaxonomyDimension.GENRE,
                            longAffinity = 0.80f,
                            conf = 0.90f,
                            recentAffinity = 0.15f,
                            recentConf = 0.85f,
                        ),
                        fp(
                            "genre.mystery",
                            TaxonomyDimension.GENRE,
                            longAffinity = 0.25f,
                            conf = 0.85f,
                            recentAffinity = 0.94f,
                            recentConf = 0.90f,
                        ),
                    ),
                ),
                candidates = listOf(
                    candidate(
                        "anilist:21",
                        "Detective Case",
                        features = listOf("genre.mystery" to 0.95f),
                        score = 0.77f,
                    ),
                    candidate("anilist:22", "Space Fleet", features = listOf("genre.sci_fi" to 0.95f), score = 0.85f),
                    candidate("anilist:23", "Idol Pop", features = listOf("genre.music" to 0.90f), score = 0.92f),
                ),
                request = TasteRankRequest(context = RecommendationContext.RECENT_INTERESTS, limit = 3),
                relevantPositiveKeys = setOf("anilist:21"),
                judgedNegativeKeys = setOf("anilist:23"),
                legacyOrderKeys = listOf("anilist:23", "anilist:22", "anilist:21"),
            ),
            // Scenario 3: Character affinity & confidence weighting
            TasteRankEvalScenario(
                id = "character_and_confidence",
                profile = profileWithFeatures(
                    features = listOf(
                        fp(
                            "theme.time_manipulation",
                            TaxonomyDimension.NARRATIVE_THEME,
                            0.95f,
                            0.12f,
                            status = PreferenceStatus.WEAK_POSITIVE,
                        ),
                        fp("genre.thriller", TaxonomyDimension.GENRE, 0.84f, 0.92f),
                    ),
                    chars = mapOf(
                        "char:tactician_1" to CharacterPreference(
                            characterId = "char:tactician_1",
                            canonicalAnimeKey = "anilist:31",
                            characterName = "Strategist",
                            role = CharacterRole.PROTAGONIST,
                            archetypes = listOf("tactician"),
                            status = PreferenceStatus.STRONG_POSITIVE,
                            affinity = 0.92f,
                            confidence = 0.88f,
                            confidenceCategory = ConfidenceCategory.HIGH,
                            positiveEvidenceMass = 3.0f,
                            negativeEvidenceMass = 0f,
                            contradictionLevel = 0f,
                            explanation = TastePreferenceExplanation("char", ContentLevel.CHARACTER, "test"),
                        ),
                    ),
                ),
                candidates = listOf(
                    candidate(
                        "anilist:31",
                        "Mind Thriller",
                        features = listOf("genre.thriller" to 0.90f),
                        score = 0.79f,
                        characterIds = listOf("char:tactician_1"),
                    ),
                    candidate(
                        "anilist:32",
                        "Speculative Loop",
                        features = listOf("theme.time_manipulation" to 0.90f),
                        score = 0.80f,
                    ),
                    candidate(
                        "anilist:33",
                        "Generic Comedy",
                        features = listOf("genre.comedy" to 0.90f),
                        score = 0.93f,
                    ),
                ),
                request = TasteRankRequest(limit = 3),
                relevantPositiveKeys = setOf("anilist:31"),
                judgedNegativeKeys = setOf("anilist:33"),
                legacyOrderKeys = listOf("anilist:33", "anilist:32", "anilist:31"),
            ),
            // Scenario 4: Soft negative penalty & hierarchical bloat fairness
            TasteRankEvalScenario(
                id = "negative_and_hierarchical_fairness",
                profile = profileWithFeatures(
                    features = listOf(
                        fp("theme.political_intrigue", TaxonomyDimension.NARRATIVE_THEME, 0.88f, 0.90f),
                        fp("genre.drama", TaxonomyDimension.GENRE, 0.78f, 0.88f),
                        fp(
                            "genre.ecchi",
                            TaxonomyDimension.GENRE,
                            -0.75f,
                            0.88f,
                            status = PreferenceStatus.STRONG_NEGATIVE,
                        ),
                    ),
                ),
                candidates = listOf(
                    candidate(
                        "anilist:41",
                        "Clean Politics",
                        features = listOf(
                            "theme.political_intrigue" to 0.90f,
                            "genre.drama" to 0.85f,
                        ),
                        score = 0.78f,
                    ),
                    candidate(
                        "anilist:42",
                        "Bloated Mixed",
                        features = listOf("theme.political_intrigue" to 0.55f, "genre.ecchi" to 0.70f) +
                            (1..16).map { i -> "story.extra_$i" to 0.60f },
                        score = 0.84f,
                    ),
                ),
                request = TasteRankRequest(limit = 2),
                relevantPositiveKeys = setOf("anilist:41"),
                judgedNegativeKeys = setOf("anilist:42"),
                legacyOrderKeys = listOf("anilist:42", "anilist:41"),
            ),
            // Scenario 5: Conditional lift tie-break & quality prior tie-break
            TasteRankEvalScenario(
                id = "conditional_and_quality_tiebreak",
                profile = profileWithFeatures(
                    features = listOf(
                        fp("genre.romance", TaxonomyDimension.GENRE, 0.70f, 0.88f),
                        fp("tone.dark_serious", TaxonomyDimension.TONE_MOOD, 0.68f, 0.88f),
                        fp("genre.comedy", TaxonomyDimension.GENRE, 0.70f, 0.88f),
                    ),
                ).copy(
                    conditionalPreferences = mapOf(
                        "cond:genre.romance+tone.dark_serious" to ConditionalPreference(
                            conditionId = "cond:genre.romance+tone.dark_serious",
                            featureIds = listOf("genre.romance", "tone.dark_serious"),
                            displayName = "Romance + Dark",
                            affinity = 0.98f,
                            interactionLift = 0.40f,
                            confidence = 0.90f,
                            confidenceCategory = ConfidenceCategory.HIGH,
                            positiveEvidenceMass = 5f,
                            negativeEvidenceMass = 0f,
                            effectiveIndependentEvidenceCount = 5f,
                            distinctAnimeCount = 5,
                            contradictionLevel = 0f,
                            latestObservedUtcMs = nowMs,
                            explanation = TastePreferenceExplanation("cond", ContentLevel.ANIME, "test"),
                        ),
                    ),
                ),
                candidates = listOf(
                    candidate(
                        "anilist:51",
                        "Dark Romance",
                        features = listOf(
                            "genre.romance" to 0.85f,
                            "tone.dark_serious" to 0.85f,
                        ),
                        score = 0.86f,
                    ),
                    candidate("anilist:52", "Plain Comedy", features = listOf("genre.comedy" to 0.85f), score = 0.52f),
                ),
                request = TasteRankRequest(limit = 2),
                relevantPositiveKeys = setOf("anilist:51"),
                judgedNegativeKeys = setOf("anilist:52"),
                legacyOrderKeys = listOf("anilist:52", "anilist:51"),
            ),
            // Scenario 6: MMR franchise diversification
            TasteRankEvalScenario(
                id = "mmr_franchise_diversity",
                profile = profileWithFeatures(
                    features = listOf(
                        fp("genre.fantasy", TaxonomyDimension.GENRE, 0.85f, 0.90f),
                    ),
                ),
                candidates = listOf(
                    candidate("anilist:61", "Dragon Saga", features = listOf("genre.fantasy" to 0.95f), score = 0.88f),
                    candidate(
                        "anilist:62",
                        "Dragon Saga Movie",
                        format = "MOVIE",
                        adaptation = SeasonAdaptationType.MOVIE,
                        features = listOf("genre.fantasy" to 0.94f),
                        score = 0.87f,
                    ),
                    candidate(
                        "anilist:63",
                        "Realm Chronicles",
                        features = listOf("genre.fantasy" to 0.90f),
                        score = 0.85f,
                    ),
                ),
                request = TasteRankRequest(limit = 2, maxPerFranchise = 1),
                relevantPositiveKeys = setOf("anilist:61", "anilist:63"),
                judgedNegativeKeys = emptySet(),
                legacyOrderKeys = listOf("anilist:61", "anilist:62", "anilist:63"),
            ),
        )

        System.getenv("YTIE_FIXTURES")?.let { exportReferenceFixtures(it, scenarios) }
        val report = TasteRankEvaluator(engine).evaluateSuite(scenarios, k = 2)
        report.baselineComparisons.forEach { m ->
            println(
                "TASTERANK_EVAL_BASELINE: name=${m.methodName} p@k=${"%.3f".format(m.precisionAtK)} " +
                    "r@k=${"%.3f".format(m.recallAtK)} ndcg=${"%.3f".format(m.ndcgAtK)} mrr=${"%.3f".format(m.mrr)} " +
                    "pair=${"%.3f".format(m.pairwiseAccuracy)} div=${"%.3f".format(m.intraListDiversity)} " +
                    "nov=${"%.3f".format(m.noveltyRate)} rep=${"%.3f".format(m.franchiseRepetitionRate)} " +
                    "exp=${"%.3f".format(m.explicitComplianceRate)} stab=${"%.3f".format(m.stabilityJaccard)} " +
                    "ground=${"%.3f".format(m.explanationGroundingRate)}",
            )
        }
        report.ablationComparisons.forEach { m ->
            println(
                "TASTERANK_EVAL_ABLATION: name=${m.methodName} ndcg=${"%.3f".format(m.ndcgAtK)} " +
                    "mrr=${"%.3f".format(m.mrr)} pair=${"%.3f".format(m.pairwiseAccuracy)} " +
                    "div=${"%.3f".format(m.intraListDiversity)} nov=${"%.3f".format(m.noveltyRate)}",
            )
        }
        val full = report.baselineComparisons.first { it.methodName == "tasterank_statistical_full" }
        val pop = report.baselineComparisons.first { it.methodName == "popularity_baseline" }
        assertTrue(full.ndcgAtK > pop.ndcgAtK)
        assertEquals(1.0f, full.explicitComplianceRate)
        assertEquals(1.0f, full.stabilityJaccard)
        assertEquals(1.0f, full.explanationGroundingRate)
    }

    private fun obs(
        featureId: String,
        dim: TaxonomyDimension,
        rel: Float,
        conf: Float,
    ) = ContentFeatureObservation(
        featureId = featureId,
        dimension = dim,
        relevance = rel,
        confidence = conf,
        provenance = MetadataProvenance(
            sourceId = "test",
            originKind = MetadataOriginKind.PROVIDER_STRUCTURED,
            extractionMethod = ExtractionMethod.STRUCTURED_TAG_MAP,
            lastRefreshedUtcMs = nowMs,
            applicableLevel = ContentLevel.ANIME,
        ),
    )

    private fun fp(
        id: String,
        dim: TaxonomyDimension,
        longAffinity: Float,
        conf: Float,
        recentAffinity: Float = longAffinity,
        recentConf: Float = conf,
        status: PreferenceStatus = if (longAffinity >=
            0f
        ) {
            PreferenceStatus.STRONG_POSITIVE
        } else {
            PreferenceStatus.STRONG_NEGATIVE
        },
        contradiction: Float = 0f,
    ) = FeaturePreference(
        featureId = id,
        dimension = dim,
        displayName = id.substringAfter('.').replace('_', ' ').replaceFirstChar(Char::uppercase),
        status = status,
        originKind = FeatureOriginKind.INFERRED,
        affinity = longAffinity,
        confidence = conf,
        confidenceCategory = ConfidenceCategory.HIGH,
        positiveEvidenceMass = if (longAffinity > 0f) 3f else 0f,
        negativeEvidenceMass = if (longAffinity < 0f) 3f else 0f,
        effectiveIndependentEvidenceCount = 3f,
        distinctAnimeCount = 3,
        latestObservedUtcMs = nowMs,
        longTermAffinity = longAffinity,
        longTermConfidence = conf,
        recentAffinity = recentAffinity,
        recentConfidence = recentConf,
        contradictionLevel = contradiction,
        evidenceQualitySummary = EvidenceQualitySummary(1f, 1f, 1f, 0f, 0f, BehaviouralDataCompleteness.COMPLETE),
        explanation = TastePreferenceExplanation(id, ContentLevel.ANIME, "test"),
    )

    private fun profileWithFeatures(
        features: List<FeaturePreference>,
        explicit: ExplicitTastePreferences = ExplicitTastePreferences(),
        chars: Map<String, CharacterPreference> = emptyMap(),
    ) = TasteFusionProfile(
        profileRevision = 7L,
        generatedAtUtcMs = nowMs,
        lastMeaningfulUpdateUtcMs = nowMs,
        explicitPreferences = explicit,
        featurePreferences = features.associateBy { it.featureId },
        characterPreferences = chars,
        stats = TasteProfileStats(
            totalFeatureCount = features.size,
            supportingAnimeCount = 10,
            totalActiveEvidenceCount = 20,
        ),
        isColdStart = false,
    )

    private fun candidate(
        key: String,
        title: String,
        features: List<Pair<String, Float>> = emptyList(),
        genres: List<String> = emptyList(),
        studios: List<String> = emptyList(),
        score: Float = 0.80f,
        year: Int = 2025,
        format: String = "TV",
        seasonOrdinal: Int? = null,
        adaptation: SeasonAdaptationType = SeasonAdaptationType.TV,
        anilistId: Int? = key.removePrefix("anilist:").toIntOrNull(),
        characterIds: List<String> = emptyList(),
        lang: CandidateLanguageMetadata = CandidateLanguageMetadata(),
        isCompleted: Boolean = false,
        isFavorite: Boolean = false,
        isRewatched: Boolean = false,
        isInLibrary: Boolean = false,
        watchStatus: CandidateWatchStatus = CandidateWatchStatus.UNWATCHED,
        hasTechFailOnly: Boolean = false,
    ): TasteRankCandidateInput {
        val obsList = features.map { (fid, w) ->
            val dim = when {
                fid.startsWith("theme.") -> TaxonomyDimension.NARRATIVE_THEME
                fid.startsWith("tone.") -> TaxonomyDimension.TONE_MOOD
                fid.startsWith("story.") -> TaxonomyDimension.STORYTELLING
                fid.startsWith("setting.") -> TaxonomyDimension.SETTING
                fid.startsWith("char.") -> TaxonomyDimension.CHARACTER_TRAIT
                else -> TaxonomyDimension.GENRE
            }
            obs(fid, dim, w.coerceIn(0.05f, 1f), 0.90f)
        }
        val chars = characterIds.map { cid ->
            CharacterContentProfile(
                characterId = cid,
                canonicalAnimeKey = key,
                name = cid,
                role = CharacterRole.PROTAGONIST,
            )
        }
        val hc = if (obsList.isNotEmpty() || chars.isNotEmpty()) {
            HierarchicalAnimeContent(
                anime = AnimeContentProfile(
                    canonicalAnimeKey = key,
                    identity = CanonicalAnimeIdentity(
                        canonicalAnimeKey = key,
                        anilistId = anilistId,
                        seasonAdaptationType = adaptation,
                        seasonOrdinal = seasonOrdinal,
                    ),
                    preferredTitle = title,
                    format = format,
                    seasonYear = year,
                    genres = genres,
                    features = obsList,
                    lastRefreshedUtcMs = nowMs,
                ),
                characters = chars,
            )
        } else {
            null
        }
        val content = normalizer.normalize(
            RawCandidateMetadata(
                candidateId = key,
                canonicalAnimeKey = key,
                title = title,
                anilistId = anilistId,
                format = format,
                year = year,
                genres = genres,
                studios = studios,
                communityScoreNormalized = score,
                seasonOrdinal = seasonOrdinal,
                adaptationTypeHint = adaptation,
                languageMetadata = lang,
                hierarchicalContent = hc,
            ),
            nowUtcMs = nowMs,
        )
        return TasteRankCandidateInput(
            content = content,
            watchStatus = watchStatus,
            isInLibrary = isInLibrary,
            isCompleted = isCompleted,
            isFavorite = isFavorite,
            isRewatched = isRewatched,
            hasRecentTechnicalFailureOnly = hasTechFailOnly,
        )
    }
}
