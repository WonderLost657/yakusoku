package tachiyomi.domain.tastefusion

import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.CorrectionStatus
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceExplanation
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.EvidenceLifecycleState
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionKind
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionRecord
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import tachiyomi.domain.behavioursense.service.PersonalBaselineEstimator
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
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.ColdStartAnimeRecord
import tachiyomi.domain.tastefusion.model.ConfidenceCategory
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.LegacyTasteCompatibilityInput
import tachiyomi.domain.tastefusion.model.PlaybackLanguagePreference
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.RejectedInferenceWatermark
import tachiyomi.domain.tastefusion.service.SyntheticTasteScenario
import tachiyomi.domain.tastefusion.service.TasteEvalExpectationKind
import tachiyomi.domain.tastefusion.service.TasteFusionEngine
import tachiyomi.domain.tastefusion.service.TasteFusionEvaluator
import tachiyomi.domain.tastefusion.service.TasteFusionInput
import tachiyomi.domain.tastefusion.service.TasteFusionRankAdapter
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import kotlin.math.abs

class TasteFusionDomainTest {

    private val now = 1_760_000_000_000L
    private val dayMs = 86_400_000L
    private val engine = TasteFusionEngine(nowUtcMsProvider = { now })

    @Test
    fun `no behavioural history preserves unknown status and zero negative inference`() {
        val profile = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(emptyList()),
                nowUtcMs = now,
            ),
        )
        profile.isColdStart shouldBe true
        profile.featurePreferences.isEmpty() shouldBe true
        profile.unknownFeatureIds shouldContain "genre.action"
        profile.unknownFeatureIds shouldContain "theme.political_intrigue"
        profile.isFeatureUnknown("genre.action") shouldBe true

        val rankScore = TasteFusionRankAdapter(profile).scoreContentVector(mapOf("genre.action" to 1.0f))
        rankScore.netAffinityScore shouldBe 0f
        rankScore.unknownFeatureCount shouldBe 1
    }

    @Test
    fun `single strongly positive anime keeps low confidence while multiple independent anime raise confidence`() {
        val singleEv = listOf(
            featureEv(
                "ev1",
                "anilist:1",
                "theme.political_intrigue",
                EvidenceDirection.POSITIVE,
                0.90f,
                0.85f,
                now - dayMs,
            ),
        )
        val singleProfile = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(singleEv), nowUtcMs = now))
        val singlePref = singleProfile.featurePreferences["theme.political_intrigue"]!!
        singlePref.affinity shouldBeGreaterThan 0.10f
        singlePref.confidence shouldBeLessThan 0.45f
        (
            singlePref.confidenceCategory == ConfidenceCategory.LOW ||
                singlePref.confidenceCategory == ConfidenceCategory.INSUFFICIENT
            ) shouldBe true

        val multiEv = (1..4).map { idx ->
            featureEv(
                "evm$idx",
                "anilist:$idx",
                "theme.political_intrigue",
                EvidenceDirection.POSITIVE,
                0.85f,
                0.85f,
                now - idx * dayMs,
            )
        }
        val multiProfile = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(multiEv), nowUtcMs = now))
        val multiPref = multiProfile.featurePreferences["theme.political_intrigue"]!!
        multiPref.affinity shouldBeGreaterThan singlePref.affinity
        multiPref.confidence shouldBeGreaterThan 0.60f
        multiPref.distinctAnimeCount shouldBe 4
    }

    @Test
    fun `hundreds of correlated observations from one anime saturate and do not outweigh independent anime`() {
        val correlated = (1..150).map { ep ->
            featureEv(
                id = "corr-$ep",
                animeKey = "anilist:100ep",
                featureId = "genre.action",
                dir = EvidenceDirection.POSITIVE,
                mag = 0.85f,
                conf = 0.80f,
                ts = now - ep * 3600_000L,
                dedupGroup = "ep_watch:100ep:$ep",
                epKey = "ep:100ep:$ep",
            )
        }
        val independent = (1..4).map { idx ->
            featureEv(
                id = "indep-$idx",
                animeKey = "anilist:indep$idx",
                featureId = "genre.mystery",
                dir = EvidenceDirection.POSITIVE,
                mag = 0.85f,
                conf = 0.85f,
                ts = now - idx * dayMs,
                dedupGroup = "anime:indep$idx",
            )
        }
        val profile = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(correlated + independent), nowUtcMs = now))
        val actionPref = profile.featurePreferences["genre.action"]!!
        val mysteryPref = profile.featurePreferences["genre.mystery"]!!

        actionPref.distinctAnimeCount shouldBe 1
        mysteryPref.distinctAnimeCount shouldBe 4
        actionPref.effectiveIndependentEvidenceCount shouldBeLessThan mysteryPref.effectiveIndependentEvidenceCount
        actionPref.confidence shouldBeLessThan mysteryPref.confidence
    }

    @Test
    fun `correlated dedupGroupId and shared sourceObservationIds collapse without inflating weight`() {
        val evs = listOf(
            featureEv(
                "d1", "anilist:1", "genre.drama", EvidenceDirection.POSITIVE, 0.8f, 0.8f, now - dayMs,
                dedupGroup = "g1", srcObs = listOf("obs-1"),
            ),
            featureEv(
                "d2", "anilist:1", "genre.drama", EvidenceDirection.POSITIVE, 0.8f, 0.8f, now - dayMs,
                dedupGroup = "g1", srcObs = listOf("obs-1"),
            ),
            featureEv(
                "d3", "anilist:1", "genre.drama", EvidenceDirection.POSITIVE, 0.8f, 0.8f, now - dayMs,
                dedupGroup = "g2", srcObs = listOf("obs-1"),
            ),
        )
        val profile = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(evs), nowUtcMs = now))
        val drama = profile.featurePreferences["genre.drama"]!!
        drama.effectiveIndependentEvidenceCount shouldBeLessThan 1.30f
        drama.distinctAnimeCount shouldBe 1
    }

    @Test
    fun `hard exclusions and strong explicit negative preferences are never overridden by behavioural inference`() {
        val positiveBehaviour = (1..5).map { idx ->
            featureEv(
                "pos$idx",
                "anilist:$idx",
                "genre.horror",
                EvidenceDirection.POSITIVE,
                0.9f,
                0.9f,
                now - idx * dayMs,
            )
        }
        val explicit = ExplicitTastePreferences(
            hardExcludedFeatureIds = setOf("genre.horror"),
            dislikedFeatureIds = setOf("theme.betrayal"),
            notInterestedAnimeKeys = setOf("anilist:999"),
            updatedAtUtcMs = now,
        )
        val profile = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(positiveBehaviour),
                explicitPreferences = explicit,
                nowUtcMs = now,
            ),
        )
        val horror = profile.featurePreferences["genre.horror"]!!
        horror.affinity shouldBe -1.0f
        horror.status shouldBe PreferenceStatus.EXPLICIT
        horror.hasExplicitDisagreement shouldBe true
        horror.contradictionLevel shouldBeGreaterThan 0.30f

        val rankScore = TasteFusionRankAdapter(profile).scoreContentVector(mapOf("genre.horror" to 1.0f))
        rankScore.isHardExcluded shouldBe true
    }

    @Test
    fun `contradictory positive and negative observations preserve conflict instead of naive average`() {
        val evs = listOf(
            featureEv("p1", "anilist:1", "theme.survival", EvidenceDirection.POSITIVE, 0.85f, 0.85f, now - 4 * dayMs),
            featureEv("p2", "anilist:2", "theme.survival", EvidenceDirection.POSITIVE, 0.85f, 0.85f, now - 3 * dayMs),
            featureEv("n1", "anilist:3", "theme.survival", EvidenceDirection.NEGATIVE, 0.85f, 0.85f, now - 2 * dayMs),
            featureEv("n2", "anilist:4", "theme.survival", EvidenceDirection.NEGATIVE, 0.85f, 0.85f, now - 1 * dayMs),
        )
        val profile = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(evs), nowUtcMs = now))
        val surv = profile.featurePreferences["theme.survival"]!!
        surv.status shouldBe PreferenceStatus.CONFLICTED
        surv.contradictionLevel shouldBeGreaterThan 0.80f
        surv.positiveEvidenceMass shouldBeGreaterThan 1.0f
        surv.negativeEvidenceMass shouldBeGreaterThan 1.0f
        surv.confidence shouldBeLessThan 0.55f
    }

    @Test
    fun `explicit rejection suppresses unchanged evidence until genuinely new evidence arrives`() {
        val oldEv = listOf(
            featureEv("old1", "anilist:10", "genre.comedy", EvidenceDirection.POSITIVE, 0.85f, 0.85f, now - 10 * dayMs),
            featureEv("old2", "anilist:11", "genre.comedy", EvidenceDirection.POSITIVE, 0.85f, 0.85f, now - 9 * dayMs),
        )
        val rejectedAt = now - 5 * dayMs
        val corr = PreferenceCorrectionRecord(
            correctionId = "corr-1",
            kind = PreferenceCorrectionKind.INFERRED_PREFERENCE_INCORRECT,
            canonicalAnimeKey = "*",
            contentFeatureId = "genre.comedy",
            createdAtUtcMs = rejectedAt,
        )
        val profileUnchanged = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(oldEv),
                corrections = listOf(corr),
                nowUtcMs = now,
            ),
        )
        val comedyUnchanged = profileUnchanged.featurePreferences["genre.comedy"]!!
        comedyUnchanged.affinity shouldBe 0f
        comedyUnchanged.correctionStatus shouldBe CorrectionStatus.USER_REJECTED

        // Re-running with explicit watermark preserved and same old evidence stays suppressed
        val profileStillSuppressed = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(oldEv),
                explicitPreferences = ExplicitTastePreferences(
                    rejectedInferredFeatures = mapOf(
                        "genre.comedy" to RejectedInferenceWatermark(
                            "genre.comedy",
                            rejectedAt,
                            setOf("old1", "old2"),
                        ),
                    ),
                ),
                nowUtcMs = now,
            ),
        )
        profileStillSuppressed.featurePreferences["genre.comedy"]!!.affinity shouldBe 0f
    }

    @Test
    fun `long term preference persists without recent activity while emerging preference rises in recent profile`() {
        val oldStable = (1..4).map { idx ->
            featureEv(
                "lt$idx",
                "anilist:lt$idx",
                "genre.mystery",
                EvidenceDirection.POSITIVE,
                0.85f,
                0.85f,
                now - (180 + idx) * dayMs,
            )
        }
        val recentEmerging = (1..3).map { idx ->
            featureEv(
                "rec$idx",
                "anilist:rec$idx",
                "theme.economics_trade",
                EvidenceDirection.POSITIVE,
                0.90f,
                0.88f,
                now - idx * 2 * dayMs,
            )
        }
        val profile = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(oldStable + recentEmerging),
                nowUtcMs = now,
            ),
        )

        val mystery = profile.featurePreferences["genre.mystery"]!!
        mystery.longTermAffinity shouldBeGreaterThan 0.30f
        mystery.longTermConfidence shouldBeGreaterThan 0.50f
        // Absence of recent mystery watching must NOT create negative mass
        mystery.negativeEvidenceMass shouldBe 0f
        mystery.recentAffinity shouldBeLessThan 0.05f

        val econ = profile.featurePreferences["theme.economics_trade"]!!
        econ.recentAffinity shouldBeGreaterThan 0.35f
        econ.recentConfidence shouldBeGreaterThan 0.40f
    }

    @Test
    fun `previously disliked anime becomes liked and highly rated anime preserves selective negative scene`() {
        val evs = listOf(
            // Anime 200 was disliked earlier, later explicitly enjoyed
            featureEv(
                "a200-neg", "anilist:200", null, EvidenceDirection.NEGATIVE, 0.70f, 0.70f, now - 30 * dayMs,
                granularity = EvidenceGranularity.ANIME, lifecycle = EvidenceLifecycleState.SUPERSEDED,
            ),
            featureEv(
                "a200-pos", "anilist:200", null, EvidenceDirection.POSITIVE, 0.90f, 0.95f, now - dayMs,
                granularity = EvidenceGranularity.ANIME, isExplicit = true,
            ),
            // Anime 201 is liked overall, but a scene feature is selectively skipped
            featureEv(
                "a201-pos", "anilist:201", null, EvidenceDirection.POSITIVE, 0.90f, 0.95f, now - 2 * dayMs,
                granularity = EvidenceGranularity.ANIME, isExplicit = true,
            ),
            featureEv(
                "a201-scene-skip", "anilist:201", "scene.exposition", EvidenceDirection.NEGATIVE, 0.55f, 0.75f,
                now - 2 * dayMs, granularity = EvidenceGranularity.SCENE, sceneId = "sc-1",
                alignmentConf =
                0.90f,
                contentConf = 0.85f,
            ),
        )
        val profile = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(evs), nowUtcMs = now))
        profile.animePreferences["anilist:200"]!!.affinity shouldBeGreaterThan 0.35f
        val a201 = profile.animePreferences["anilist:201"]!!
        a201.affinity shouldBeGreaterThan 0.35f
        a201.hasSceneConflict shouldBe true
        profile.featurePreferences["scene.exposition"]!!.affinity shouldBeLessThan -0.05f
    }

    @Test
    fun `conditional preference distinguishes genuine synergy from coincidental co-occurrence`() {
        // User dislikes fantasy alone (on anime 1,2) and dislikes kingdom building alone? No: user likes
        // fantasy+kingdom_building together (3,4,5)
        // while disliking fantasy+action (1,2)
        val evs = listOf(
            featureEv("f1", "anilist:c1", "genre.fantasy", EvidenceDirection.NEGATIVE, 0.8f, 0.85f, now - 5 * dayMs),
            featureEv("a1", "anilist:c1", "genre.action", EvidenceDirection.NEGATIVE, 0.8f, 0.85f, now - 5 * dayMs),
            featureEv("f2", "anilist:c2", "genre.fantasy", EvidenceDirection.NEGATIVE, 0.8f, 0.85f, now - 4 * dayMs),
            featureEv("a2", "anilist:c2", "genre.action", EvidenceDirection.NEGATIVE, 0.8f, 0.85f, now - 4 * dayMs),
            featureEv("f3", "anilist:c3", "genre.fantasy", EvidenceDirection.POSITIVE, 0.9f, 0.9f, now - 3 * dayMs),
            featureEv(
                "k3",
                "anilist:c3",
                "theme.kingdom_building",
                EvidenceDirection.POSITIVE,
                0.9f,
                0.9f,
                now - 3 * dayMs,
            ),
            featureEv("f4", "anilist:c4", "genre.fantasy", EvidenceDirection.POSITIVE, 0.9f, 0.9f, now - 2 * dayMs),
            featureEv(
                "k4",
                "anilist:c4",
                "theme.kingdom_building",
                EvidenceDirection.POSITIVE,
                0.9f,
                0.9f,
                now - 2 * dayMs,
            ),
            featureEv("f5", "anilist:c5", "genre.fantasy", EvidenceDirection.POSITIVE, 0.9f, 0.9f, now - 1 * dayMs),
            featureEv(
                "k5",
                "anilist:c5",
                "theme.kingdom_building",
                EvidenceDirection.POSITIVE,
                0.9f,
                0.9f,
                now - 1 * dayMs,
            ),
        )
        val profile = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(evs), nowUtcMs = now))
        val cond = profile.conditionalPreferences["cond:genre.fantasy+theme.kingdom_building"]!!
        cond.affinity shouldBeGreaterThan 0.25f
        cond.interactionLift shouldBeGreaterThan 0.05f
        cond.distinctAnimeCount shouldBe 3

        // 2-anime conditional stays low confidence (< 0.50)
        val twoOnly = evs.filter { it.canonicalAnimeKey in setOf("anilist:c3", "anilist:c4") }
        val twoProfile = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(twoOnly), nowUtcMs = now))
        val twoCond = twoProfile.conditionalPreferences["cond:genre.fantasy+theme.kingdom_building"]!!
        twoCond.confidence shouldBeLessThan 0.50f
    }

    @Test
    fun `parent-child hierarchy shares child upward without double-counting and never propagates downward`() {
        val childOnly = listOf(
            featureEv(
                "kb1",
                "anilist:h1",
                "theme.kingdom_building",
                EvidenceDirection.POSITIVE,
                0.9f,
                0.9f,
                now - 2 * dayMs,
            ),
            featureEv(
                "kb2",
                "anilist:h2",
                "theme.kingdom_building",
                EvidenceDirection.POSITIVE,
                0.9f,
                0.9f,
                now - dayMs,
            ),
            featureEv("psy1", "anilist:h3", "genre.psychological", EvidenceDirection.POSITIVE, 0.9f, 0.9f, now - dayMs),
        )
        val profile = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(childOnly), nowUtcMs = now))

        // theme.political_intrigue is parent of theme.kingdom_building -> receives bounded upward share
        val parent = profile.featurePreferences["theme.political_intrigue"]!!
        val child = profile.featurePreferences["theme.kingdom_building"]!!
        parent.affinity shouldBeGreaterThan 0.05f
        parent.affinity shouldBeLessThan child.affinity

        // genre.psychological has no downward propagation to specific children/archetypes
        profile.isFeatureUnknown("char.strategic_mastermind") shouldBe true
    }

    @Test
    fun `uncertain alignment or missing scene metadata does not fabricate scene preference`() {
        val unalignedScene = featureEv(
            id = "sc-unaligned",
            animeKey = "anilist:300",
            featureId = "scene.strategic_revelation",
            dir = EvidenceDirection.POSITIVE,
            mag = 0.9f,
            conf = 0.85f,
            ts = now - dayMs,
            granularity = EvidenceGranularity.SCENE,
            sceneId = "sc-300",
            alignmentConf = 0.25f, // below 0.50 threshold!
            contentConf = 0.90f,
        )
        val alignedScene = featureEv(
            id = "sc-aligned",
            animeKey = "anilist:301",
            featureId = "scene.negotiation",
            dir = EvidenceDirection.POSITIVE,
            mag = 0.9f,
            conf = 0.85f,
            ts = now - dayMs,
            granularity = EvidenceGranularity.SCENE,
            sceneId = "sc-301",
            alignmentConf = 0.92f,
            contentConf = 0.90f,
        )
        val profile = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(listOf(unalignedScene, alignedScene)),
                includeSpoilers = true,
                nowUtcMs = now,
            ),
        )
        profile.isFeatureUnknown("scene.strategic_revelation") shouldBe true
        profile.featurePreferences["scene.negotiation"]!!.affinity shouldBeGreaterThan 0.10f
    }

    @Test
    fun `character preference stays independent of anime rating and does not project onto all traits`() {
        val content = HierarchicalAnimeContent(
            anime = AnimeContentProfile(
                canonicalAnimeKey = "anilist:400",
                identity = CanonicalAnimeIdentity("anilist:400", 400),
                preferredTitle = "Show 400",
            ),
            characters = listOf(
                CharacterContentProfile(
                    characterId = "char-400-1",
                    canonicalAnimeKey = "anilist:400",
                    name = "Character A",
                    role = CharacterRole.PROTAGONIST,
                    archetypes = listOf("char.strategic_mastermind", "char.stoic_composed"),
                ),
                CharacterContentProfile(
                    characterId = "char-400-2",
                    canonicalAnimeKey = "anilist:400",
                    name = "Character B",
                    role = CharacterRole.SUPPORTING,
                ),
            ),
        )
        val evs = listOf(
            featureEv(
                "a400-neg", "anilist:400", null, EvidenceDirection.NEGATIVE, 0.85f, 0.90f, now - dayMs,
                granularity = EvidenceGranularity.ANIME, isExplicit = true,
            ),
            featureEv(
                "c400-pos", "anilist:400", null, EvidenceDirection.POSITIVE, 0.90f, 0.92f, now - dayMs,
                granularity = EvidenceGranularity.CHARACTER, characterId = "char-400-1", isExplicit = true,
            ),
        )
        val profile = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(evs),
                contentByAnime = mapOf("anilist:400" to content),
                nowUtcMs = now,
            ),
        )
        profile.animePreferences["anilist:400"]!!.hasCharacterConflict shouldBe true
        profile.characterPreferences["char-400-1"]!!.affinity shouldBeGreaterThan 0.35f
        // Character B was NOT liked merely because anime or Character A was touched
        profile.characterPreferences.containsKey("char-400-2") shouldBe false
        // Character A traits were NOT blindly inferred from liking Character A
        profile.isFeatureUnknown("char.strategic_mastermind") shouldBe true
        profile.isFeatureUnknown("char.stoic_composed") shouldBe true
    }

    @Test
    fun `cold start uses library and legacy compatibility conservatively and out-of-order inputs are deterministic`() {
        val coldProfile = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(emptyList()),
                coldStartAnime = listOf(
                    ColdStartAnimeRecord(
                        canonicalAnimeKey = "anilist:500",
                        genres = listOf("Mystery", "Thriller"),
                        isFavorite = true,
                        isCompleted = true,
                        observedAtUtcMs = null,
                    ),
                ),
                nowUtcMs = now,
            ),
        )
        coldProfile.isColdStart shouldBe true
        coldProfile.featurePreferences["genre.mystery"]!!.affinity shouldBeGreaterThan 0.05f
        coldProfile.featurePreferences["genre.mystery"]!!.confidence shouldBeLessThan 0.45f

        val legacyOnly = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(emptyList()),
                legacyCompatibility = LegacyTasteCompatibilityInput(
                    positiveGenreWeights = mapOf("drama" to 6.0),
                    negativeGenreWeights = mapOf("horror" to 4.0),
                ),
                nowUtcMs = now,
            ),
        )
        legacyOnly.coldStartLegacyUsed shouldBe true
        legacyOnly.featurePreferences["genre.drama"]!!.affinity shouldBeGreaterThan 0.05f
        legacyOnly.featurePreferences["genre.drama"]!!.confidence shouldBeLessThan 0.40f

        // Out-of-order deterministic invariance
        val evs = listOf(
            featureEv("o1", "anilist:1", "genre.action", EvidenceDirection.POSITIVE, 0.8f, 0.8f, now - 5 * dayMs),
            featureEv("o2", "anilist:2", "genre.action", EvidenceDirection.NEGATIVE, 0.6f, 0.7f, now - 2 * dayMs),
            featureEv("o3", "anilist:3", "genre.drama", EvidenceDirection.POSITIVE, 0.9f, 0.9f, now - dayMs),
        )
        val pForward = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(evs), nowUtcMs = now))
        val pReverse = engine.buildProfile(TasteFusionInput(ledger = ledgerOf(evs.reversed()), nowUtcMs = now))
        abs(pForward.featureAffinity("genre.action") - pReverse.featureAffinity("genre.action")) shouldBeLessThan 1e-6f
        abs(pForward.featureAffinity("genre.drama") - pReverse.featureAffinity("genre.drama")) shouldBeLessThan 1e-6f
    }

    @Test
    fun `playback language and strict exclusions plus evaluation suite comparison`() {
        val sessions = (1..4).map { i ->
            PlaybackSessionRecord(
                playbackSessionId = "s-$i",
                appSessionId = "app-$i",
                canonicalAnimeKey = "anilist:$i",
                localAnimeId = i.toLong(),
                anilistId = i,
                episodeKey = "ep:$i",
                localEpisodeId = i.toLong(),
                sourceId = 17L,
                editionKey = "ed:sub",
                startedAtUtcMs = now - i * dayMs,
                endedAtUtcMs = now - i * dayMs + 1_200_000L,
                startedMonotonicMs = 1_000L,
                endedMonotonicMs = 1_201_000L,
                initialPositionMs = 0L,
                finalPositionMs = 1_200_000L,
                episodeDurationMs = 1_440_000L,
                activeWatchMs = 1_200_000L,
                mediaConsumedMs = 1_200_000L,
                pausedMs = 0L,
                bufferingMs = 0L,
                pipMs = 0L,
                wallClockMs = 1_200_000L,
                completionState = "COMPLETED",
                selectedLanguage = "JapaneseSub",
                selectedQuality = "1080p",
            )
        }
        val profile = engine.buildProfile(
            TasteFusionInput(
                ledger = ledgerOf(emptyList()),
                playbackSessions = sessions,
                explicitPreferences = ExplicitTastePreferences(strictExcludedLanguages = setOf("EnglishDub")),
                nowUtcMs = now,
            ),
        )
        profile.playbackPreferences.inferredLanguageMode shouldBe PlaybackLanguagePreference.SUB
        profile.playbackPreferences.preferredQuality shouldBe "1080p"
        profile.playbackPreferences.strictExcludedAudioLanguages shouldContain "EnglishDub"

        // Evaluation comparison across baselines
        val scenarios = listOf(
            SyntheticTasteScenario(
                id = "s-pos",
                targetFeatureId = "theme.political_intrigue",
                expectation = TasteEvalExpectationKind.POSITIVE,
                input = TasteFusionInput(
                    ledger = ledgerOf(
                        (1..3).map {
                            featureEv(
                                "p$it",
                                "anilist:$it",
                                "theme.political_intrigue",
                                EvidenceDirection.POSITIVE,
                                0.85f,
                                0.85f,
                                now - it * dayMs,
                            )
                        },
                    ),
                    nowUtcMs = now,
                ),
            ),
            SyntheticTasteScenario(
                id = "s-neg",
                targetFeatureId = "genre.horror",
                expectation = TasteEvalExpectationKind.NEGATIVE,
                input = TasteFusionInput(
                    ledger = ledgerOf(
                        (1..3).map {
                            featureEv(
                                "n$it",
                                "anilist:n$it",
                                "genre.horror",
                                EvidenceDirection.NEGATIVE,
                                0.85f,
                                0.85f,
                                now - it * dayMs,
                            )
                        },
                    ),
                    nowUtcMs = now,
                ),
            ),
            SyntheticTasteScenario(
                id = "s-conf",
                targetFeatureId = "theme.survival",
                expectation = TasteEvalExpectationKind.CONFLICTED,
                input = TasteFusionInput(
                    ledger = ledgerOf(
                        listOf(
                            featureEv(
                                "cp1",
                                "anilist:1",
                                "theme.survival",
                                EvidenceDirection.POSITIVE,
                                0.85f,
                                0.85f,
                                now - 2 * dayMs,
                            ),
                            featureEv(
                                "cn1",
                                "anilist:2",
                                "theme.survival",
                                EvidenceDirection.NEGATIVE,
                                0.85f,
                                0.85f,
                                now - dayMs,
                            ),
                        ),
                    ),
                    nowUtcMs = now,
                ),
            ),
            SyntheticTasteScenario(
                id = "s-unk",
                targetFeatureId = "theme.time_manipulation",
                expectation = TasteEvalExpectationKind.UNKNOWN,
                input = TasteFusionInput(ledger = ledgerOf(emptyList()), nowUtcMs = now),
            ),
            SyntheticTasteScenario(
                id = "s-exp",
                targetFeatureId = "genre.action",
                expectation = TasteEvalExpectationKind.EXPLICIT_OVERRIDE,
                input = TasteFusionInput(
                    ledger = ledgerOf(
                        (1..4).map {
                            featureEv(
                                "ep$it",
                                "anilist:$it",
                                "genre.action",
                                EvidenceDirection.POSITIVE,
                                0.9f,
                                0.9f,
                                now - it * dayMs,
                            )
                        },
                    ),
                    explicitPreferences = ExplicitTastePreferences(hardExcludedFeatureIds = setOf("genre.action")),
                    nowUtcMs = now,
                ),
            ),
            SyntheticTasteScenario(
                id = "s-cond",
                targetFeatureId = "genre.fantasy",
                secondaryFeatureId = "theme.kingdom_building",
                expectation = TasteEvalExpectationKind.CONDITIONAL_POSITIVE,
                input = TasteFusionInput(
                    ledger = ledgerOf(
                        (1..3).flatMap { i ->
                            listOf(
                                featureEv(
                                    "cf$i",
                                    "anilist:c$i",
                                    "genre.fantasy",
                                    EvidenceDirection.POSITIVE,
                                    0.9f,
                                    0.9f,
                                    now - i * dayMs,
                                ),
                                featureEv(
                                    "ck$i",
                                    "anilist:c$i",
                                    "theme.kingdom_building",
                                    EvidenceDirection.POSITIVE,
                                    0.9f,
                                    0.9f,
                                    now - i * dayMs,
                                ),
                            )
                        },
                    ),
                    nowUtcMs = now,
                ),
            ),
            SyntheticTasteScenario(
                id = "s-hier",
                targetFeatureId = "theme.political_intrigue",
                expectation = TasteEvalExpectationKind.POSITIVE,
                input = TasteFusionInput(
                    ledger = ledgerOf(
                        (1..2).map { i ->
                            featureEv(
                                "hk$i",
                                "anilist:hk$i",
                                "theme.kingdom_building",
                                EvidenceDirection.POSITIVE,
                                0.9f,
                                0.9f,
                                now - i * dayMs,
                            )
                        },
                    ),
                    nowUtcMs = now,
                ),
            ),
            SyntheticTasteScenario(
                id = "s-inf",
                targetFeatureId = "genre.comedy",
                comparatorFeatureId = "genre.mystery",
                expectation = TasteEvalExpectationKind.RESIST_SINGLE_ANIME_INFLATION,
                input = TasteFusionInput(
                    ledger = ledgerOf(
                        (1..80).map { ep ->
                            featureEv(
                                "inf$ep", "anilist:long1", "genre.comedy", EvidenceDirection.POSITIVE, 0.85f,
                                0.85f, now - ep * 3600_000L, dedupGroup = "ep:$ep", epKey = "ep:$ep",
                            )
                        } +
                            (1..4).map { i ->
                                featureEv(
                                    "mys$i",
                                    "anilist:m$i",
                                    "genre.mystery",
                                    EvidenceDirection.POSITIVE,
                                    0.85f,
                                    0.85f,
                                    now - i * dayMs,
                                )
                            },
                    ),
                    nowUtcMs = now,
                ),
            ),
        )

        val report = TasteFusionEvaluator(engine).evaluate(scenarios, genuineConfirmedLabelCount = 0)
        println("TASTEFUSION_EVAL_REPORT: $report")
        report.fullTasteFusionMetrics.directionAccuracy shouldBe 1.0f
        report.fullTasteFusionMetrics.explicitComplianceRate shouldBe 1.0f
        report.fullTasteFusionMetrics.contradictionPreservationRate shouldBe 1.0f
        report.fullTasteFusionMetrics.evidenceInflationResistance shouldBe 1.0f
        report.fullTasteFusionMetrics.conditionalRecoveryRate shouldBe 1.0f
        (report.fullTasteFusionMetrics.directionAccuracy > report.legacyBaselineMetrics.directionAccuracy) shouldBe true
        (report.fullTasteFusionMetrics.directionAccuracy > report.naiveAdditiveMetrics.directionAccuracy) shouldBe true
        report.modelFeasibility.learnedModelEnabledInProduction shouldBe false
    }

    private fun featureEv(
        id: String,
        animeKey: String,
        featureId: String?,
        dir: EvidenceDirection,
        mag: Float,
        conf: Float,
        ts: Long,
        granularity: EvidenceGranularity =
            if (featureId == null) EvidenceGranularity.ANIME else EvidenceGranularity.CONTENT_FEATURE,
        dedupGroup: String = "g:$id",
        epKey: String? = null,
        sceneId: String? = null,
        characterId: String? = null,
        srcObs: List<String> = emptyList(),
        isExplicit: Boolean = false,
        contentConf: Float = 0.85f,
        alignmentConf: Float = 1.0f,
        lifecycle: EvidenceLifecycleState = EvidenceLifecycleState.ACTIVE,
    ): PreferenceEvidence = PreferenceEvidence(
        evidenceId = id,
        dedupGroupId = dedupGroup,
        sourceObservationIds = srcObs,
        canonicalAnimeKey = animeKey,
        episodeKey = epKey,
        sceneId = sceneId,
        characterId = characterId,
        contentFeatureId = featureId,
        granularity = granularity,
        evidenceType =
        if (isExplicit) {
            PreferenceEvidenceType.POSITIVE_EXPLICIT_FEEDBACK
        } else {
            PreferenceEvidenceType
                .POSITIVE_BEHAVIOURAL
        },
        direction = dir,
        magnitude = mag,
        confidence = conf,
        contentAnnotationConfidence = contentConf,
        timelineAlignmentConfidence = alignmentConf,
        behaviouralDataCompleteness = BehaviouralDataCompleteness.COMPLETE,
        firstObservedUtcMs = ts,
        latestObservedUtcMs = ts,
        lifecycleState = lifecycle,
        isExplicit = isExplicit,
        explanation = EvidenceExplanation(
            summary = "Evidence $id for ${featureId ?: animeKey}",
            confidenceLabel = "moderate",
            isExplicit = isExplicit,
        ),
    )

    private fun ledgerOf(evidences: List<PreferenceEvidence>): PreferenceEvidenceLedger {
        return PreferenceEvidenceLedger(
            generatedAtUtcMs = now,
            evidences = evidences,
            unresolvedContentObservations = emptyList(),
            featureSummaries = emptyMap(),
            animeSummaries = emptyMap(),
            personalBaseline = PersonalBaselineEstimator().estimateBaseline(
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                updatedAtUtcMs = now,
            ),
        )
    }
}
