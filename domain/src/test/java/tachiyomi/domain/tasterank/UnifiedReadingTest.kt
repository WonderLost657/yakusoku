package tachiyomi.domain.tasterank

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.behavioursense.model.EvidenceDirection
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
import tachiyomi.domain.tasterank.service.ReadingCatalogCandidate
import tachiyomi.domain.tasterank.service.RecommendationQualityEvaluator
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.input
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
        val one = listOf(visit, engaged, engaged, engaged.copy(chapter = 2))
        assertTrue(sense.readingLedger(one, 2000).evidences.isEmpty())
        val returns = one + engaged.copy(session = "return", time = 1800)
        val evidence = sense.readingLedger(returns, 2000).evidences.single()
        assertEquals(EvidenceDirection.POSITIVE, evidence.direction)
        assertEquals(2, evidence.supportingObservationCount)
        assertEquals(evidence, sense.readingLedger(returns, 2000).evidences.single())
    }

    @Test fun sharedAndDirectPrecedence() {
        val source = profile("PREFERRED")
        val blended = profile().withTransfer(source, emptyMap())
        assertEquals(setOf(action), blended.transferred)
        assertEquals(
            source.featurePreferences.getValue(action).confidence / 4,
            blended.profile.featurePreferences.getValue(action).confidence,
        )
        assertTrue(engine.readingMatches(listOf(book), blended.profile).isNotEmpty())
        assertTrue(profile("DISLIKED").withTransfer(source, emptyMap()).transferred.isEmpty())
        assertTrue(profile().withTransfer(profile("HARD_EXCLUDED"), emptyMap()).transferred.isEmpty())
        val shared = profile().withTransfer(source, mapOf(action to "HARD_EXCLUDED"))
        assertTrue(shared.transferred.isEmpty())
        assertTrue(engine.readingMatches(listOf(book), shared.profile).isEmpty())
        assertFalse(transferable("scene.action_sequence"))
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
