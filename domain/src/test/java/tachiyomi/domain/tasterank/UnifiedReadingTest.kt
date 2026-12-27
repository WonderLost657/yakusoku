package tachiyomi.domain.tasterank

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.behavioursense.model.ReadingSession
import tachiyomi.domain.behavioursense.model.readingKey
import tachiyomi.domain.behavioursense.service.BehaviourSenseEngine
import tachiyomi.domain.behavioursense.service.readingLedger
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.service.readingCandidate
import tachiyomi.domain.contentsense.service.workFeatures
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.tastefusion.service.readingProfile
import tachiyomi.domain.tastefusion.service.transferable
import tachiyomi.domain.tastefusion.service.withTransfer
import tachiyomi.domain.tasterank.ml.DeepResidualMlpRankerModel
import tachiyomi.domain.tasterank.ml.SerializedModelArtifact
import tachiyomi.domain.tasterank.ml.TasteRankFeatureSchemaV1
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.TasteRankSchema
import tachiyomi.domain.tasterank.service.ReadingCatalogCandidate
import tachiyomi.domain.tasterank.service.RecommendationQualityEvaluator
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.input
import tachiyomi.domain.tasterank.service.normalizeMangaFranchiseRoot
import tachiyomi.domain.tasterank.service.rankReadingCatalog
import tachiyomi.domain.tasterank.service.readingFollowUps
import tachiyomi.domain.tasterank.service.readingMatches
import tachiyomi.domain.tasterank.service.readingQuality
import tachiyomi.domain.tasterank.service.toReadingCandidateInput

class UnifiedReadingTest {
    private val book = Manga.create().copy(
        id = 1,
        source = 7,
        title = "Twin",
        url = "/a",
        genre = listOf("Action", "Manhwa"),
    )
    private val action = "genre.action"
    private val visit =
        ReadingObservation(book.readingKey(), 7, "v", ReadingKind.VISIBLE, 1000, 1, features = listOf(action))
    private val engaged = visit.copy(kind = ReadingKind.ENGAGED)
    private val engine = TasteRankEngine()
    private fun profile(choice: String? = null) = readingProfile(
        emptyList(),
        if (choice == null) emptyMap() else mapOf(action to choice),
        emptyMap(),
        1000,
    )

    @Test fun sourceEditionAndWorkLevel() {
        assertNotEquals("anilist:1", book.readingKey())
        assertNotEquals(book.readingKey(), book.copy(source = 8).readingKey())
        assertNotEquals(book.readingKey(), book.copy(url = "/b").readingKey())
        assertFalse(book.readingKey().contains("/a"))
        val feature = book.workFeatures().first { it.featureId == action }
        assertEquals(ContentLevel.MANGA, feature.provenance.applicableLevel)
        assertEquals("manga-source:7", feature.provenance.sourceId)
        assertEquals("manhwa", book.readingCandidate().content.format)
        assertTrue(book.copy(genre = null).workFeatures().isEmpty())
    }

    @Test fun rotationNavigationAndIdle() {
        val session = ReadingSession()
        val first = session.observe(1, 0, 100, -1)!!
        assertNull(session.observe(1, 0, 200, -1))
        assertNull(session.observe(1, 1, 300, -1))
        assertEquals(first.first to ReadingKind.ENGAGED, session.observe(1, 1, 400, 350))
        assertNull(session.observe(1, 2, 500, 450))
        assertEquals(first.first to ReadingKind.VISIBLE, session.observe(2, 0, 600, 500))
        assertNull(session.observe(2, 0, 400000, 500))
        assertNotEquals(first.first, session.observe(2, 0, 400001, 400000)!!.first)
    }

    @Test fun visibilityAndDuplicatesDoNotEstablishPreference() {
        val sense = BehaviourSenseEngine()
        val singleChapter = listOf(visit, engaged, engaged)
        assertTrue(sense.readingLedger(singleChapter, 2000).evidences.isEmpty())

        // 1 engaged session with 2 distinct chapters -> mild binge-start CONTINUITY_ENGAGEMENT
        val bingeStart = singleChapter + engaged.copy(chapter = 2, time = 1200)
        val bingeEvidence = sense.readingLedger(bingeStart, 2000).evidences.single()
        assertEquals(EvidenceDirection.POSITIVE, bingeEvidence.direction)
        assertEquals(PreferenceEvidenceType.CONTINUITY_ENGAGEMENT, bingeEvidence.evidenceType)
        assertEquals(0.48f, bingeEvidence.magnitude)
        assertEquals(0.35f, bingeEvidence.confidence)

        // 2 distinct sessions -> moderate RECURRING_INTEREST
        val twoSessions = listOf(engaged, engaged.copy(session = "s2", time = 1800))
        val twoEv = sense.readingLedger(twoSessions, 2000).evidences.single()
        assertEquals(PreferenceEvidenceType.RECURRING_INTEREST, twoEv.evidenceType)
        assertEquals(0.62f, twoEv.magnitude)
        assertEquals(0.50f, twoEv.confidence)
        assertEquals(2, twoEv.supportingObservationCount)
        assertEquals(twoEv, sense.readingLedger(twoSessions, 2000).evidences.single())

        // 3 distinct sessions -> higher RECURRING_INTEREST
        val threeSessions = twoSessions + engaged.copy(session = "s3", time = 1900)
        val threeEv = sense.readingLedger(threeSessions, 2000).evidences.single()
        assertEquals(0.72f, threeEv.magnitude)
        assertEquals(0.65f, threeEv.confidence)

        // 4+ distinct sessions -> deep COMPLETE evidence
        val fourSessions = threeSessions + engaged.copy(session = "s4", time = 1950)
        val fourEv = sense.readingLedger(fourSessions, 2000).evidences.single()
        assertEquals(BehaviouralDataCompleteness.COMPLETE, fourEv.behaviouralDataCompleteness)
        assertTrue(fourEv.magnitude in 0.80f..0.88f)
        assertTrue(fourEv.confidence in 0.72f..0.88f)

        // 1 session with 6 distinct chapters -> deep COMPLETE binge evidence
        val sixChapterBinge = (1L..6L).map { ch ->
            engaged.copy(session = "binge", chapter = ch, time = 1000L + ch * 100L)
        }
        val sixEv = sense.readingLedger(sixChapterBinge, 2000).evidences.single()
        assertEquals(BehaviouralDataCompleteness.COMPLETE, sixEv.behaviouralDataCompleteness)
        assertTrue(sixEv.magnitude in 0.80f..0.88f)
        assertTrue(sixEv.confidence in 0.72f..0.88f)
    }

    @Test fun libraryAddPriorAndIgnoredImpressionFatigue() {
        val sense = BehaviourSenseEngine()
        val libAdd = visit.copy(kind = ReadingKind.LIBRARY_ADD, session = "lib1", time = 1000)
        val libEv = sense.readingLedger(listOf(libAdd), 2000).evidences.single()
        assertEquals(EvidenceDirection.POSITIVE, libEv.direction)
        assertEquals(0.38f, libEv.magnitude)
        assertEquals(0.28f, libEv.confidence)

        // Stronger ENGAGED evidence supersedes LIBRARY_ADD prior for the same work+feature
        val withEngaged = listOf(
            libAdd,
            engaged.copy(session = "e1", time = 1100),
            engaged.copy(session = "e2", time = 1200),
        )
        val engagedEv = sense.readingLedger(withEngaged, 2000).evidences.single()
        assertEquals(0.62f, engagedEv.magnitude)
        assertEquals(0.50f, engagedEv.confidence)

        // 3 distinct ignored IMPRESSION sessions emit mild NEGATIVE fatigue evidence
        val impressions = (1..3).map { i ->
            visit.copy(kind = ReadingKind.IMPRESSION, session = "imp$i", time = 1000L + i * 100L)
        }
        val fatigueEv = sense.readingLedger(impressions, 2000).evidences.single()
        assertEquals(EvidenceDirection.NEGATIVE, fatigueEv.direction)
        assertEquals(0.22f, fatigueEv.magnitude)
        assertEquals(0.20f, fatigueEv.confidence)

        // Any SELECTION/DETAILS/ENGAGED suppresses fatigue on that work
        val withClick = impressions + visit.copy(kind = ReadingKind.SELECTION, session = "imp3", time = 1400L)
        assertTrue(sense.readingLedger(withClick, 2000).evidences.isEmpty())
    }

    @Test fun sharedAndDirectPrecedence() {
        val source = profile("PREFERRED")
        val blended = profile().withTransfer(source, emptyMap())
        assertEquals(setOf(action), blended.transferred)
        assertEquals(
            source.featurePreferences.getValue(action).confidence * 0.35f,
            blended.profile.featurePreferences.getValue(action).confidence,
            1e-5f,
        )
        assertTrue(engine.readingMatches(listOf(book), blended.profile).isNotEmpty())
        assertTrue(profile("DISLIKED").withTransfer(source, emptyMap()).transferred.isEmpty())
        assertTrue(profile().withTransfer(profile("HARD_EXCLUDED"), emptyMap()).transferred.isEmpty())
        val shared = profile().withTransfer(source, mapOf(action to "HARD_EXCLUDED"))
        assertTrue(shared.transferred.isEmpty())
        assertTrue(engine.readingMatches(listOf(book), shared.profile).isEmpty())
        assertFalse(transferable("scene.action_sequence"))
        assertFalse(transferable("format.tv"))
        assertTrue(transferable("story.single_protagonist_focus"))
        assertTrue(transferable("char.intelligent_protagonist"))
    }

    @Test fun crossMediaTransferReinforcesSameSignWithoutOverridingExplicitOrRejected() {
        val story = "story.single_protagonist_focus"
        val charTrait = "char.intelligent_protagonist"
        val engagedEvents = listOf(
            ReadingObservation(
                "manga:1",
                1,
                "s1",
                ReadingKind.ENGAGED,
                1000,
                1,
                features = listOf(action, story, charTrait),
            ),
            ReadingObservation(
                "manga:1",
                1,
                "s2",
                ReadingKind.ENGAGED,
                1500,
                1,
                features = listOf(action, story, charTrait),
            ),
        )
        val target = readingProfile(engagedEvents, emptyMap(), emptyMap(), 2000)
        val source = readingProfile(
            emptyList(),
            mapOf(action to "PREFERRED", story to "PREFERRED", charTrait to "PREFERRED"),
            emptyMap(),
            2000,
        )
        val beforeActionConf = target.featurePreferences.getValue(action).confidence
        val srcActionConf = source.featurePreferences.getValue(action).confidence

        val blended = target.withTransfer(source, emptyMap())
        assertEquals(
            kotlin.math.min(0.98f, beforeActionConf + 0.12f * srcActionConf),
            blended.profile.featurePreferences.getValue(action).confidence,
            1e-5f,
        )
        // Explicit target stays untouched
        val explicitTarget = readingProfile(engagedEvents, mapOf(action to "DISLIKED"), emptyMap(), 2000)
        val explicitBlended = explicitTarget.withTransfer(source, emptyMap())
        assertEquals(
            explicitTarget.featurePreferences.getValue(action).confidence,
            explicitBlended.profile.featurePreferences.getValue(action).confidence,
            1e-5f,
        )
        // Rejected inferred feature stays unboosted
        val rejectedTarget = readingProfile(engagedEvents, emptyMap(), mapOf(action to "1800"), 2000)
        val rejectedBlended = rejectedTarget.withTransfer(source, emptyMap())
        assertEquals(
            rejectedTarget.featurePreferences.getValue(action).confidence,
            rejectedBlended.profile.featurePreferences.getValue(action).confidence,
            1e-5f,
        )
    }

    @Test fun franchiseRootNormalizationAndLearnedModelScoringPath() {
        assertEquals(
            normalizeMangaFranchiseRoot("Tokyo Ghoul", "id1"),
            normalizeMangaFranchiseRoot("Tokyo Ghoul:re", "id2"),
        )
        assertEquals(
            normalizeMangaFranchiseRoot("Chainsaw Man", "id1"),
            normalizeMangaFranchiseRoot("Chainsaw Man Part 2", "id2"),
        )
        assertEquals(
            normalizeMangaFranchiseRoot("Attack on Titan", "id1"),
            normalizeMangaFranchiseRoot("Attack on Titan Season 2", "id2"),
        )
        assertEquals(
            normalizeMangaFranchiseRoot("One Punch Man", "id1"),
            normalizeMangaFranchiseRoot("One Punch Man 2nd", "id2"),
        )
        assertEquals(
            normalizeMangaFranchiseRoot("JoJo", "id1"),
            normalizeMangaFranchiseRoot("JoJo III", "id2"),
        )

        val dim = TasteRankFeatureSchemaV1.FEATURE_DIM
        val dims = DeepResidualMlpRankerModel.DEFAULT_HIDDEN_DIMS
        val (d1, d2, d3) = dims
        val deepModel = DeepResidualMlpRankerModel(
            modelId = "manga-deep-test",
            inputDim = dim,
            hiddenDims = dims,
            w1 = FloatArray(dim * d1) { 0.01f },
            b1 = FloatArray(d1) { 0f },
            g1 = FloatArray(d1) { 1f },
            w2 = FloatArray(d1 * d2) { 0.01f },
            b2 = FloatArray(d2) { 0f },
            g2 = FloatArray(d2) { 1f },
            w3 = FloatArray(d2 * d3) { 0.01f },
            b3 = FloatArray(d3) { 0f },
            g3 = FloatArray(d3) { 1f },
            w4 = FloatArray(d3) { 0.02f },
            b4 = 0.02f,
            wSkip = FloatArray(dim) { 0.01f },
        )
        val weights = DeepResidualMlpRankerModel.packWeights(deepModel)
        val biases = DeepResidualMlpRankerModel.packBiases(deepModel)
        val checksum = SerializedModelArtifact.computeChecksum(
            modelKind = "DEEP_MLP",
            modelId = "manga-deep-test",
            schemaVersion = TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION,
            schemaHash = TasteRankFeatureSchemaV1.SCHEMA_HASH,
            inputDim = dim,
            hiddenDim = d1,
            weights = weights,
            biases = biases,
            hiddenDims = dims,
        )
        val artifact = SerializedModelArtifact(
            modelKind = "DEEP_MLP",
            modelId = "manga-deep-test",
            schemaVersion = TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION,
            schemaHash = TasteRankFeatureSchemaV1.SCHEMA_HASH,
            inputDim = dim,
            hiddenDim = d1,
            hiddenDims = dims,
            weights = weights,
            biases = biases,
            checksumSha256 = checksum,
            genuineLabelCount = 250,
            holdoutNdcgGain = 0.04f,
            holdoutPairwiseGain = 0.05f,
            isValidatedForProduction = true,
        )
        val pool = listOf(
            ReadingCatalogCandidate("tg1", 1, "Tokyo Ghoul", listOf("Action"), averageScore = 85),
            ReadingCatalogCandidate("tg2", 2, "Tokyo Ghoul:re", listOf("Action"), averageScore = 84),
            ReadingCatalogCandidate("other", 3, "Vagabond", listOf("Action"), averageScore = 83),
        )
        val result = engine.rankReadingCatalog(
            candidates = pool,
            profile = profile("PREFERRED"),
            limit = 2,
            engineMode = TasteRankEngineMode.TASTERANK_LEARNED,
            modelArtifact = artifact,
        )
        assertTrue(result.mlModelActive)
        assertEquals(TasteRankSchema.ML_ALGORITHM_VERSION, result.algorithmVersion)
        assertEquals(listOf("tg1", "other"), result.ranked.map { it.candidate.content.candidateId })
    }

    @Test fun actualRankingAndFallback() {
        val pool =
            listOf(book, book.copy(source = 8), book.copy(id = 3, favorite = true), book.copy(id = 4, genre = null))
        assertTrue(engine.readingMatches(pool, profile()).isEmpty())
        assertTrue(engine.readingMatches(pool, profile("HARD_EXCLUDED")).isEmpty())
        assertEquals(2, engine.readingMatches(pool, profile("PREFERRED")).size)
    }

    @Test fun correctionsStaySeparate() {
        val rejected = mapOf(action to "1000")
        val manga = readingProfile(emptyList(), mapOf(action to "PREFERRED"), rejected, 2000)
        assertTrue(action in manga.explicitPreferences.preferredFeatureIds)
        assertTrue(action in manga.explicitPreferences.rejectedInferredFeatures)
        assertTrue(action in profile("PREFERRED").explicitPreferences.preferredFeatureIds)
        assertTrue(profile("PREFERRED").explicitPreferences.rejectedInferredFeatures.isEmpty())
    }

    @Test fun followUpsRequireSelectionAndWindow() {
        val day = RecommendationQualityEvaluator.DEFAULT_ATTRIBUTION_WINDOW_MS
        val shown = visit.copy(kind = ReadingKind.IMPRESSION, context = "Home:false", time = 1000)
        val selected = shown.copy(kind = ReadingKind.SELECTION, time = 2000)
        val details = shown.copy(kind = ReadingKind.DETAILS, time = 3000)

        assertTrue(readingFollowUps(listOf(selected, details)).isEmpty())
        val rows = readingFollowUps(
            listOf(shown, selected, details, details, details.copy(kind = ReadingKind.LIBRARY_ADD)),
        )
        assertEquals(
            mapOf(ReadingKind.DETAILS to 1, ReadingKind.LIBRARY_ADD to 1),
            rows.getValue("Home:false"),
        )
        assertTrue(readingFollowUps(listOf(shown, selected, details.copy(time = 2000 + day + 1))).isEmpty())
        assertTrue(
            readingFollowUps(listOf(shown, selected.copy(time = 1000 + day + 1), details.copy(time = 1000 + day + 2)))
                .isEmpty(),
        )
    }

    @Test fun evaluationRequiresSameRequestAndSurface() {
        val shown = visit.copy(kind = ReadingKind.IMPRESSION, context = "Explore:true")
        val selected = shown.copy(kind = ReadingKind.SELECTION, time = 1200)
        val evaluator = RecommendationQualityEvaluator()
        val rows = listOf(shown, selected.copy(session = "wrong"), selected.copy(context = "Home:true"))
        assertEquals(0, evaluator.readingQuality(rows).getValue(shown.context).selections)
        assertEquals(1, evaluator.readingQuality(rows + selected + selected).getValue(shown.context).selections)
        assertTrue(evaluator.readingQuality(listOf(selected.copy(context = "Orphan:true"))).isEmpty())
    }

    @Test fun sourceIndependentCatalogueHonorsPreferencesAndExclusions() {
        val work = ReadingCatalogCandidate("anilist_manga_9", 9, "Aster", listOf("Action"))
        val input = work.toReadingCandidateInput()
        assertNull(input.content.sourceId)
        assertEquals("anilist_manga:9", input.content.canonicalAnimeKey)
        val pool = listOf(
            work,
            work.copy(candidateId = "saved", anilistId = 10, isInLibrary = true),
            work.copy(candidateId = "dismissed", anilistId = 11, isDismissed = true),
            work.copy(candidateId = "restricted", anilistId = 12, isAdult = true),
        )
        assertEquals(
            work.candidateId,
            engine.rankReadingCatalog(pool, profile("PREFERRED")).ranked.single().candidate.content.candidateId,
        )
        assertTrue(engine.rankReadingCatalog(pool, profile("HARD_EXCLUDED")).ranked.isEmpty())
        assertTrue(
            engine.rankReadingCatalog(
                listOf(work, work.copy(isInLibrary = true)),
                profile("PREFERRED"),
            ).ranked.isEmpty(),
        )
    }
}
