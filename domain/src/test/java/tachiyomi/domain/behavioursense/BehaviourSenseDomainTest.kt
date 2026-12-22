package tachiyomi.domain.behavioursense

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.ConfoundingFactor
import tachiyomi.domain.behavioursense.model.CorrectionStatus
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.EvidenceLifecycleState
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionKind
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionRecord
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import tachiyomi.domain.behavioursense.model.ReconstructedSequencePattern
import tachiyomi.domain.behavioursense.model.RepeatViewingClassification
import tachiyomi.domain.behavioursense.service.AnimeBehaviourSenseInput
import tachiyomi.domain.behavioursense.service.BehaviourSenseEngine
import tachiyomi.domain.behavioursense.service.BehaviourSenseEvaluator
import tachiyomi.domain.behavioursense.service.LabeledBehaviouralScenario
import tachiyomi.domain.behavioursense.service.PlaybackInteractionInterpreter
import tachiyomi.domain.behavioursense.service.ScenarioGroundTruthPolarity
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.contentsense.model.CanonicalAnimeIdentity
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.EpisodeContentProfile
import tachiyomi.domain.contentsense.model.ExtractionMethod
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.MetadataProvenance
import tachiyomi.domain.contentsense.model.SceneContentAnnotation
import tachiyomi.domain.contentsense.model.SceneType
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.EventOrigin
import tachiyomi.domain.ytie.model.EvidenceQuality
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.SeekDirection
import tachiyomi.domain.ytie.model.SeekObservation
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.WatchLifecycleState
import tachiyomi.domain.ytie.model.WatchedInterval
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.model.YtieScreenContext

class BehaviourSenseDomainTest {

    private val now = 1_750_000_000_000L
    private val engine = BehaviourSenseEngine(nowUtcMs = { now })

    @Test
    fun `repeated searches and details visits without playback produce curiosity not enjoyment`() {
        val key = "anilist:101"
        val events = listOf(
            searchEvent("e1", key, "app1", now - 5 * 86_400_000L),
            detailsEndEvent("e2", key, "app1", now - 5 * 86_400_000L + 20_000L, 20_000L, converted = false),
            searchEvent("e3", key, "app2", now - 2 * 86_400_000L),
            detailsEndEvent("e4", key, "app2", now - 2 * 86_400_000L + 15_000L, 15_000L, converted = false),
        )
        val input = AnimeBehaviourSenseInput(
            canonicalAnimeKey = key,
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = key,
                detailsVisitCount = 2,
                activeDetailsDwellMs = 35_000L,
                visitsWithoutPlayback = 2,
                searchRelatedVisitCount = 2,
                searchRecurrenceSessions = 2,
            ),
            events = events,
            sessions = emptyList(),
            timelines = emptyList(),
        )
        val out = engine.analyzeAnime(input, engine.computeBaseline(emptyList()))
        out.sequences.map { it.pattern } shouldContain ReconstructedSequencePattern.FREQUENTLY_SEARCHED_NEVER_WATCHED
        out.sequences.map { it.pattern } shouldContain ReconstructedSequencePattern.DETAILS_EXIT_REVISIT
        out.evidences.none { it.direction == EvidenceDirection.POSITIVE } shouldBe true
        out.evidences.any { it.direction == EvidenceDirection.NEUTRAL_CURIOSITY } shouldBe true
    }

    @Test
    fun `long details dwell caused by inactivity is detected as confounder and excluded from baseline`() {
        val key = "anilist:102"
        val afkDwell = detailsEndEvent(
            id = "e-afk",
            animeKey = key,
            appSession = "app1",
            ts = now - 100_000L,
            dwellMs = 25L * 60_000L,
            converted = false,
            interacted = false,
        )
        val normalDwell = detailsEndEvent(
            id = "e-norm",
            animeKey = "anilist:103",
            appSession = "app2",
            ts = now - 50_000L,
            dwellMs = 14_000L,
            converted = true,
            interacted = true,
        )
        val inpAfk = AnimeBehaviourSenseInput(
            canonicalAnimeKey = key,
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = key,
                detailsVisitCount = 1,
                activeDetailsDwellMs = 25L * 60_000L,
            ),
            events = listOf(afkDwell),
            sessions = emptyList(),
            timelines = emptyList(),
        )
        val inpNorm = AnimeBehaviourSenseInput(
            canonicalAnimeKey = "anilist:103",
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = "anilist:103",
                detailsVisitCount = 1,
                activeDetailsDwellMs = 14_000L,
            ),
            events = listOf(normalDwell),
            sessions = emptyList(),
            timelines = emptyList(),
        )
        val baseline = engine.computeBaseline(listOf(inpAfk, inpNorm))
        // AFK 25m dwell must NOT pull baseline median up to minutes
        (baseline.detailsDwellMs.median < 30_000.0) shouldBe true
        val out = engine.analyzeAnime(inpAfk, baseline)
        out.confounderReport.confounders shouldContain ConfoundingFactor.SUSPECTED_INACTIVITY_DWELL
    }

    @Test
    fun `buffering abandonment and error restarts withhold negative content preference and separate source signal`() {
        val key = "anilist:104"
        val failedSession = session(
            id = "s1",
            animeKey = key,
            epKey = "ep:1",
            start = now - 300_000L,
            activeMs = 25_000L,
            bufferingMs = 45_000L,
            bufferCount = 5,
            completion = "ERROR",
            err = TechnicalErrorCategory.NETWORK_HTTP,
            sourceId = 99L,
        )
        val retrySession = session(
            id = "s2",
            animeKey = key,
            epKey = "ep:1",
            start = now - 200_000L,
            activeMs = 20_000L,
            bufferingMs = 40_000L,
            bufferCount = 4,
            completion = "PARTIAL",
            err = TechnicalErrorCategory.NONE,
            sourceId = 99L,
        )
        val input = AnimeBehaviourSenseInput(
            canonicalAnimeKey = key,
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = key,
                playbackSessionCount = 2,
                episodesStarted = 1,
                technicalFailureCount = 1,
                watchLifecycleState = WatchLifecycleState.EXPLICIT_DROPPED,
                hasExplicitDropSignal = true,
                evidenceQuality = EvidenceQuality.CONFOUNDED_TECHNICAL,
            ),
            events = listOf(
                YtieEventEnvelope(
                    eventId = "drop-ev",
                    eventType = YtieEventType.WATCH_STATUS_CHANGED,
                    occurredAtUtcMs = now - 100_000L,
                    timezoneOffsetMinutes = 0,
                    timezoneId = "UTC",
                    elapsedRealtimeMs = 100L,
                    appSessionId = "app1",
                    canonicalAnimeKey = key,
                    originScreen = YtieScreenContext.ANIME_DETAILS.name,
                    payload = YtieEventPayload.LibraryFeedback("watch_status", "WATCHING", "DROPPED"),
                ),
            ),
            sessions = listOf(failedSession, retrySession),
            timelines = listOf(
                EpisodeTimeline(
                    key, 104L, "ep:1", 1L, "ed:1", 99L, 1_440_000L, activeWatchMs = 45_000L,
                    sessionCount = 2,
                ),
            ),
            content = sampleContent(key, listOf("genre.drama")),
        )
        val out = engine.analyzeAnime(input, engine.computeBaseline(emptyList()))
        out.confounderReport.shouldWithholdNegativeContentInference shouldBe true
        // Anime content must NOT be marked negative!
        out.evidences.none {
            it.granularity != EvidenceGranularity.PLAYBACK_SOURCE && it.direction == EvidenceDirection.NEGATIVE
        } shouldBe true
        out.evidences.any { it.evidenceType == PreferenceEvidenceType.TECHNICAL_CONFOUNDER } shouldBe true
        // Source preference IS recorded separately as negative
        out.evidences.any {
            it.granularity == EvidenceGranularity.PLAYBACK_SOURCE && it.direction == EvidenceDirection.NEGATIVE
        } shouldBe true
    }

    @Test
    fun `partial inactivity without drop stays insufficient while explicit drop without confounders is negative`() {
        val keyInactive = "anilist:105"
        val partialInput = AnimeBehaviourSenseInput(
            canonicalAnimeKey = keyInactive,
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = keyInactive,
                episodesStarted = 1,
                episodesCompleted = 0,
                watchLifecycleState = WatchLifecycleState.INACTIVE_UNFINISHED,
                evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
            ),
            events = emptyList(),
            sessions = listOf(
                session(
                    "s-p",
                    keyInactive,
                    "ep:1",
                    now - 50L * 86_400_000L,
                    activeMs = 600_000L,
                    completion = "PARTIAL",
                ),
            ),
            timelines = listOf(
                EpisodeTimeline(
                    keyInactive, 105L, "ep:1", 1L, "ed:1", 17L, 1_440_000L,
                    activeWatchMs = 600_000L, sessionCount = 1,
                ),
            ),
        )
        val partialOut = engine.analyzeAnime(partialInput, engine.computeBaseline(emptyList()))
        partialOut.evidences.none { it.direction == EvidenceDirection.NEGATIVE } shouldBe true
        partialOut.evidences.any { it.direction == EvidenceDirection.INSUFFICIENT } shouldBe true

        val keyDropped = "anilist:106"
        val droppedInput = AnimeBehaviourSenseInput(
            canonicalAnimeKey = keyDropped,
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = keyDropped,
                episodesStarted = 2,
                episodesCompleted = 1,
                watchLifecycleState = WatchLifecycleState.EXPLICIT_DROPPED,
                hasExplicitDropSignal = true,
                evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
            ),
            events = listOf(
                YtieEventEnvelope(
                    eventId = "drop-106",
                    eventType = YtieEventType.WATCH_STATUS_CHANGED,
                    occurredAtUtcMs = now - 10_000L,
                    timezoneOffsetMinutes = 0,
                    timezoneId = "UTC",
                    elapsedRealtimeMs = 500L,
                    appSessionId = "app1",
                    canonicalAnimeKey = keyDropped,
                    originScreen = YtieScreenContext.ANIME_DETAILS.name,
                    payload = YtieEventPayload.LibraryFeedback("watch_status", "WATCHING", "DROPPED"),
                ),
            ),
            sessions = listOf(
                session(
                    "s-d1",
                    keyDropped,
                    "ep:1",
                    now - 100_000L,
                    activeMs = 1_400_000L,
                    completion = "COMPLETED",
                ),
            ),
            timelines = listOf(
                EpisodeTimeline(
                    keyDropped, 106L, "ep:1", 1L, "ed:1", 17L, 1_440_000L,
                    activeWatchMs = 1_400_000L, sessionCount = 1, completed = true,
                ),
            ),
        )
        val droppedOut = engine.analyzeAnime(droppedInput, engine.computeBaseline(emptyList()))
        droppedOut.evidences.any { it.direction == EvidenceDirection.NEGATIVE } shouldBe true
    }

    @Test
    fun `months-later resumption and currently airing anime are handled fairly without penalty`() {
        val key = "anilist:107"
        val s1 = session("s1", key, "ep:1", now - 90L * 86_400_000L, activeMs = 1_400_000L, completion = "COMPLETED")
        val s2 = session("s2", key, "ep:2", now - 1_000_000L, activeMs = 1_400_000L, completion = "COMPLETED")
        val input = AnimeBehaviourSenseInput(
            canonicalAnimeKey = key,
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = key,
                episodesStarted = 2,
                episodesCompleted = 2,
                evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
            ),
            events = emptyList(),
            sessions = listOf(s1, s2),
            timelines = listOf(
                EpisodeTimeline(
                    key, 107L, "ep:1", 1L, "ed:1", 17L, 1_440_000L, activeWatchMs = 1_400_000L,
                    sessionCount = 1, completed = true,
                ),
                EpisodeTimeline(
                    key, 107L, "ep:2", 2L, "ed:1", 17L, 1_440_000L, activeWatchMs = 1_400_000L,
                    sessionCount = 1, completed = true,
                ),
            ),
            content = sampleContent(key, listOf("genre.mystery"), totalEpisodes = 24),
            isCurrentlyAiring = true,
            availableEpisodesCount = 2, // Only 2 episodes released so far!
        )
        val out = engine.analyzeAnime(input, engine.computeBaseline(emptyList()))
        out.continuity.returnedAfterProlongedInactivity shouldBe true
        out.continuity.completionFractionOfAvailable shouldBe 1.0f
        out.evidences.any {
            it.evidenceType == PreferenceEvidenceType.CONTINUITY_ENGAGEMENT &&
                it.direction == EvidenceDirection.POSITIVE
        } shouldBe true
    }

    @Test
    fun `rewatch vs dialogue rewind vs scene replay vs OP-ED skip vs selective skip vs missing scene preservation`() {
        val key = "anilist:108"
        val interpreter = PlaybackInteractionInterpreter()

        // 1. Deliberate scene replay (aligned) + dialogue recovery rewind + missing scene replay
        val ep1Key = "ep:108:1"
        val ep2Key = "ep:108:2"
        val edKey = "ed:sub"
        val content = HierarchicalAnimeContent(
            anime = AnimeContentProfile(
                canonicalAnimeKey = key,
                identity = CanonicalAnimeIdentity(key, 108),
                preferredTitle = "Annotated Show",
                features = listOf(obs("genre.drama", TaxonomyDimension.GENRE, 0.8f, 0.9f)),
            ),
            episodes = listOf(
                EpisodeContentProfile(
                    episodeKey = ep1Key,
                    canonicalAnimeKey = key,
                    episodeNumber = 1.0,
                    features = listOf(obs("theme.political_intrigue", TaxonomyDimension.NARRATIVE_THEME, 0.8f, 0.85f)),
                    confidence = 0.85f,
                ),
            ),
            scenes = listOf(
                SceneContentAnnotation(
                    sceneId = "sc-op",
                    canonicalAnimeKey = key,
                    episodeKey = ep1Key,
                    referenceEditionKey = edKey,
                    startPositionMs = 0L,
                    endPositionMs = 90_000L,
                    sceneType = SceneType.OPENING_ENDING_RECAP,
                    annotationConfidence = 0.95f,
                    timestampAlignmentConfidence = 1.0f,
                ),
                SceneContentAnnotation(
                    sceneId = "sc-neg",
                    canonicalAnimeKey = key,
                    episodeKey = ep1Key,
                    referenceEditionKey = edKey,
                    startPositionMs = 400_000L,
                    endPositionMs = 520_000L,
                    sceneType = SceneType.NEGOTIATION,
                    features = listOf(obs("scene.negotiation", TaxonomyDimension.SCENE_CHARACTERISTIC, 0.9f, 0.9f)),
                    annotationConfidence = 0.9f,
                    timestampAlignmentConfidence = 1.0f,
                ),
                SceneContentAnnotation(
                    sceneId = "sc-com",
                    canonicalAnimeKey = key,
                    episodeKey = ep1Key,
                    referenceEditionKey = edKey,
                    startPositionMs = 700_000L,
                    endPositionMs = 800_000L,
                    sceneType = SceneType.COMEDIC_SEQUENCE,
                    features = listOf(
                        obs(
                            "scene.comedic_sequence",
                            TaxonomyDimension.SCENE_CHARACTERISTIC,
                            0.85f,
                            0.85f,
                        ),
                    ),
                    annotationConfidence = 0.85f,
                    timestampAlignmentConfidence = 1.0f,
                ),
            ),
        )

        val tl1 = EpisodeTimeline(
            canonicalAnimeKey = key,
            localAnimeId = 108L,
            episodeKey = ep1Key,
            localEpisodeId = 1L,
            editionKey = edKey,
            sourceId = 17L,
            episodeDurationMs = 1_440_000L,
            intervals = listOf(
                WatchedInterval(90_000L, 400_000L, visitCount = 1, editionKey = edKey),
                WatchedInterval(
                    400_000L,
                    520_000L,
                    visitCount = 3,
                    editionKey = edKey,
                ), // Deliberate replay of negotiation scene
                WatchedInterval(520_000L, 620_000L, visitCount = 1, editionKey = edKey),
                WatchedInterval(
                    620_000L,
                    632_000L,
                    visitCount = 2,
                    editionKey = edKey,
                ), // Short 12s dialogue recovery rewind
                WatchedInterval(632_000L, 700_000L, visitCount = 1, editionKey = edKey),
                // Skipped [0..90s] OP AND skipped [700s..800s] comedic scene!
                WatchedInterval(800_000L, 1_440_000L, visitCount = 1, editionKey = edKey),
            ),
            uniqueCoverageMs = 1_250_000L,
            activeWatchMs = 2_400_000L,
            sessionCount = 2,
            rewatchCount = 1,
            completed = true,
        )
        // Ep2 has NO scene annotations & NO alignment, yet user replayed [300s..360s] 3x!
        val tl2NoScenes = EpisodeTimeline(
            canonicalAnimeKey = key,
            localAnimeId = 108L,
            episodeKey = ep2Key,
            localEpisodeId = 2L,
            editionKey = "ed:unaligned",
            sourceId = 17L,
            episodeDurationMs = 1_440_000L,
            intervals = listOf(
                WatchedInterval(0L, 300_000L, visitCount = 1, editionKey = "ed:unaligned"),
                WatchedInterval(300_000L, 360_000L, visitCount = 3, editionKey = "ed:unaligned"),
                WatchedInterval(360_000L, 1_440_000L, visitCount = 1, editionKey = "ed:unaligned"),
            ),
            uniqueCoverageMs = 1_440_000L,
            activeWatchMs = 1_560_000L,
            sessionCount = 2,
            completed = true,
        )

        val s1a = session("s1a", key, ep1Key, now - 200_000L, activeMs = 1_200_000L, completion = "COMPLETED").copy(
            appSessionId = "app1",
            intervals = listOf(WatchedInterval(400_000L, 520_000L, 1, editionKey = edKey)),
            seeks = listOf(
                SeekObservation(700_000L, 800_000L, SeekDirection.FORWARD, now - 180_000L),
                SeekObservation(632_000L, 620_000L, SeekDirection.BACKWARD, now - 170_000L),
            ),
        )
        val s1b = session("s1b", key, ep1Key, now - 100_000L, activeMs = 1_200_000L, completion = "COMPLETED").copy(
            appSessionId = "app2",
            intervals = listOf(WatchedInterval(400_000L, 520_000L, 1, editionKey = edKey)),
            seeks = listOf(
                SeekObservation(700_000L, 800_000L, SeekDirection.FORWARD, now - 90_000L),
            ),
        )
        val s2a = session("s2a", key, ep2Key, now - 80_000L, activeMs = 1_400_000L, completion = "COMPLETED").copy(
            appSessionId = "app1",
            editionKey = "ed:unaligned",
            intervals = listOf(WatchedInterval(300_000L, 360_000L, 1, editionKey = "ed:unaligned")),
        )
        val s2b = session("s2b", key, ep2Key, now - 40_000L, activeMs = 160_000L, completion = "PARTIAL").copy(
            appSessionId = "app2",
            editionKey = "ed:unaligned",
            intervals = listOf(WatchedInterval(300_000L, 360_000L, 1, editionKey = "ed:unaligned")),
        )

        val replays = interpreter.interpretReplays(listOf(tl1, tl2NoScenes), listOf(s1a, s1b, s2a, s2b), content)
        replays.any { it.classification == RepeatViewingClassification.DELIBERATE_EPISODE_REWATCH } shouldBe true
        replays.any {
            it.classification == RepeatViewingClassification.DELIBERATE_SCENE_REPLAY &&
                "scene.negotiation" in it.matchedFeatureIds
        } shouldBe true
        replays.any { it.classification == RepeatViewingClassification.DIALOGUE_RECOVERY_REWIND } shouldBe true

        val skips = interpreter.interpretSkips(listOf(tl1), listOf(s1a, s1b), content)
        skips.any { it.isKnownOpEdRecap } shouldBe true
        skips.any { it.isRepeatedSelectiveSkip && "scene.comedic_sequence" in it.matchedFeatureIds } shouldBe true

        val input = AnimeBehaviourSenseInput(
            canonicalAnimeKey = key,
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = key,
                episodesStarted = 2,
                episodesCompleted = 2,
                rewatchCount = 1,
                explicitRatingNormalized = 0.85,
                evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
            ),
            events = emptyList(),
            sessions = listOf(s1a, s1b, s2a, s2b),
            timelines = listOf(tl1, tl2NoScenes),
            content = content,
        )
        val out = engine.analyzeAnime(input, engine.computeBaseline(emptyList()))
        // OP skip must NEVER produce negative evidence
        out.evidences.none {
            it.contentFeatureId == "scene.opening_ending_recap" &&
                it.direction == EvidenceDirection.NEGATIVE
        } shouldBe true
        // Within-anime contrastive dislike for selectively skipped comedic scene
        out.evidences.any {
            it.evidenceType == PreferenceEvidenceType.CONTRASTIVE_FEATURE_SIGNAL &&
                it.contentFeatureId == "scene.comedic_sequence" &&
                it.direction == EvidenceDirection.NEGATIVE
        } shouldBe true
        // Unknown scene on ep2 must be preserved without fabricating scene tags
        out.unresolvedObservations.any {
            it.episodeKey == ep2Key &&
                it.reason == "MISSING_SCENE_METADATA"
        } shouldBe true
        out.evidences.any {
            it.needsContentBackfill &&
                it.evidenceType == PreferenceEvidenceType.UNRESOLVED_OBSERVATION
        } shouldBe true
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `process death incomplete session caps confidence despite high magnitude and explicit correction overrides inference`() {
        val key = "anilist:109"
        val incompleteSession = session(
            "s-inc",
            key,
            "ep:1",
            now - 50_000L,
            activeMs = 1_200_000L,
            completion = "INTERRUPTED",
        )
            .copy(isIncomplete = true, errorCategory = TechnicalErrorCategory.PROCESS_INTERRUPTION)
        val incompleteTl = EpisodeTimeline(
            canonicalAnimeKey = key,
            localAnimeId = 109L,
            episodeKey = "ep:1",
            localEpisodeId = 1L,
            editionKey = "ed:1",
            sourceId = 17L,
            episodeDurationMs = 1_440_000L,
            uniqueCoverageMs = 1_200_000L,
            activeWatchMs = 1_200_000L,
            sessionCount = 1,
            completed = true,
            isIncomplete = true,
            incompleteReason = "process_death",
        )
        val inp = AnimeBehaviourSenseInput(
            canonicalAnimeKey = key,
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = key,
                episodesStarted = 1,
                episodesCompleted = 1,
                incompleteTimelineCount = 1,
                evidenceQuality = EvidenceQuality.PARTIAL_RECORDED,
            ),
            events = emptyList(),
            sessions = listOf(incompleteSession),
            timelines = listOf(incompleteTl),
        )
        val out = engine.analyzeAnime(inp, engine.computeBaseline(emptyList()))
        val contEv = out.evidences.first { it.evidenceType == PreferenceEvidenceType.CONTINUITY_ENGAGEMENT }
        contEv.behaviouralDataCompleteness shouldBe BehaviouralDataCompleteness.INCOMPLETE_PROCESS_DEATH
        contEv.magnitude shouldBeGreaterThan 0.7f
        contEv.confidence shouldBeLessThan 0.55f

        // Apply explicit user correction overriding positive inference with dislike
        val correctedOut = engine.analyzeAnime(
            inp.copy(
                corrections = listOf(
                    PreferenceCorrectionRecord(
                        correctionId = "c-1",
                        kind = PreferenceCorrectionKind.DISLIKED_ANIME,
                        canonicalAnimeKey = key,
                        createdAtUtcMs = now,
                    ),
                ),
            ),
            engine.computeBaseline(emptyList()),
        )
        correctedOut.evidences.any {
            it.isExplicit &&
                it.direction == EvidenceDirection.NEGATIVE &&
                it.correctionStatus == CorrectionStatus.USER_CORRECTED
        } shouldBe true
        correctedOut.evidences.first { it.evidenceType == PreferenceEvidenceType.CONTINUITY_ENGAGEMENT }
            .lifecycleState shouldBe EvidenceLifecycleState.SUPERSEDED
    }

    @Test
    fun `long anime deduplication, cross-anime contrastive, and bounded conditional preferences`() {
        val inputs = listOf(
            // Positive anime 1 (long 50-ep show) with politics + strategic conflict
            AnimeBehaviourSenseInput(
                canonicalAnimeKey = "anilist:201",
                animeFeatures = AnimeBehaviouralFeatures(
                    canonicalAnimeKey = "anilist:201",
                    episodesStarted = 50,
                    episodesCompleted = 50,
                    explicitRatingNormalized = 0.90,
                    evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
                ),
                events = emptyList(),
                sessions = listOf(session("s201", "anilist:201", "ep:201:1", now - 20_000L, 1_400_000L, "COMPLETED")),
                timelines = listOf(
                    EpisodeTimeline(
                        "anilist:201", 201L, "ep:201:1", 1L, "ed:1", 17L, 1_440_000L,
                        activeWatchMs = 1_400_000L, sessionCount = 1, completed = true,
                    ),
                ),
                content = sampleContent(
                    "anilist:201",
                    listOf(
                        "genre.fantasy",
                        "theme.strategic_conflict",
                        "theme.political_intrigue",
                    ),
                ),
            ),
            // Positive anime 2 sharing fantasy + strategic conflict
            AnimeBehaviourSenseInput(
                canonicalAnimeKey = "anilist:202",
                animeFeatures = AnimeBehaviouralFeatures(
                    canonicalAnimeKey = "anilist:202",
                    episodesStarted = 12,
                    episodesCompleted = 12,
                    explicitRatingNormalized = 0.85,
                    evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
                ),
                events = emptyList(),
                sessions = listOf(session("s202", "anilist:202", "ep:202:1", now - 10_000L, 1_400_000L, "COMPLETED")),
                timelines = listOf(
                    EpisodeTimeline(
                        "anilist:202", 202L, "ep:202:1", 1L, "ed:1", 17L, 1_440_000L,
                        activeWatchMs = 1_400_000L, sessionCount = 1, completed = true,
                    ),
                ),
                content = sampleContent("anilist:202", listOf("genre.fantasy", "theme.strategic_conflict")),
            ),
            // Negative exposed anime sharing genre.fantasy (without strategic_conflict!)
            AnimeBehaviourSenseInput(
                canonicalAnimeKey = "anilist:203",
                animeFeatures = AnimeBehaviouralFeatures(
                    canonicalAnimeKey = "anilist:203",
                    episodesStarted = 2,
                    episodesCompleted = 1,
                    explicitRatingNormalized = 0.25,
                    hasExplicitDropSignal = true,
                    watchLifecycleState = WatchLifecycleState.EXPLICIT_DROPPED,
                    evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
                ),
                events = emptyList(),
                sessions = listOf(session("s203", "anilist:203", "ep:203:1", now - 5_000L, 1_400_000L, "COMPLETED")),
                timelines = listOf(
                    EpisodeTimeline(
                        "anilist:203", 203L, "ep:203:1", 1L, "ed:1", 17L, 1_440_000L,
                        activeWatchMs = 1_400_000L, sessionCount = 1, completed = true,
                    ),
                ),
                content = sampleContent("anilist:203", listOf("genre.fantasy", "scene.comedic_sequence")),
            ),
        )

        val ledger = engine.buildEvidenceLedger(inputs)
        // Contrastive evidence highlights theme.strategic_conflict (in 2 positive, 0 negative)
        ledger.evidences.any {
            it.evidenceType == PreferenceEvidenceType.CONTRASTIVE_FEATURE_SIGNAL &&
                it.contentFeatureId == "theme.strategic_conflict" &&
                it.direction == EvidenceDirection.POSITIVE
        } shouldBe true
        // Conditional evidence captures genre.fantasy + theme.strategic_conflict
        ledger.evidences.any {
            it.evidenceType == PreferenceEvidenceType.CONDITIONAL_FEATURE_COMBINATION &&
                it.contentFeatureId == "genre.fantasy" &&
                "theme.strategic_conflict" in it.secondaryFeatureIds
        } shouldBe true
        // Spoiler-free default check
        ledger.evidences.none { it.explanation.containsSpoilers } shouldBe true
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `evaluation suite shows sequence and baseline-aware BehaviourSense outperform naive fixed-weight and isolated heuristics`() {
        val scenarios = buildEvaluationSuite()
        val evaluator = BehaviourSenseEvaluator(engine)
        val report = evaluator.evaluate(scenarios, genuineExplicitLabelCount = 0)

        println(
            "BEHAVIOURSENSE_EVAL_REPORT: " +
                "fixedAcc=${report.fixedWeightMetrics.accuracy} " +
                "fixedFP=${report.fixedWeightMetrics.falsePositivePreferenceRate} " +
                "isolatedAcc=${report.isolatedHeuristicMetrics.accuracy} " +
                "isolatedFN=${report.isolatedHeuristicMetrics.falseNegativePreferenceRate} " +
                "seqAcc=${report.sequenceAwareMetrics.accuracy} " +
                "baselineAcc=${report.baselineAwareMetrics.accuracy} " +
                "ambigRate=${report.baselineAwareMetrics.ambiguityPreservationRate} " +
                "confounderSep=${report.baselineAwareMetrics.confounderSeparationRate} " +
                "mlDecision=${report.classifierFeasibility.retentionDecision}",
        )

        (report.baselineAwareMetrics.accuracy > report.fixedWeightMetrics.accuracy) shouldBe true
        (report.baselineAwareMetrics.accuracy > report.isolatedHeuristicMetrics.accuracy) shouldBe true
        report.baselineAwareMetrics.ambiguityPreservationRate shouldBeGreaterThan 0.85f
        report.baselineAwareMetrics.confounderSeparationRate shouldBeGreaterThan 0.85f
        report.classifierFeasibility.retentionDecision shouldBe "RETAIN_DETERMINISTIC_CONFIDENCE_AWARE"
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `uncertain edition alignment, cold start, format baselines, conflicting signals, and out-of-order dedup events`() {
        val key = "anilist:401"
        val epKey = "ep:401:1"
        val contentWithOtherEdition = HierarchicalAnimeContent(
            anime = AnimeContentProfile(
                canonicalAnimeKey = key,
                identity = CanonicalAnimeIdentity(key, 401),
                preferredTitle = "Short Format Show",
                format = "TV_SHORT",
                features = listOf(obs("genre.comedy", TaxonomyDimension.GENRE, 0.8f, 0.9f)),
            ),
            scenes = listOf(
                SceneContentAnnotation(
                    sceneId = "sc-other-ed",
                    canonicalAnimeKey = key,
                    episodeKey = epKey,
                    referenceEditionKey = "ed:bluray-ref",
                    startPositionMs = 50_000L,
                    endPositionMs = 100_000L,
                    sceneType = SceneType.COMEDIC_SEQUENCE,
                    annotationConfidence = 0.9f,
                    timestampAlignmentConfidence = 1.0f,
                ),
            ),
        )
        // Out-of-order + duplicate event IDs + conflicting favorite + dislike + unaligned edition replay
        val outOfOrderEvents = listOf(
            detailsEndEvent("dup-e", key, "app2", now - 10_000L, 12_000L, true),
            detailsEndEvent("dup-e", key, "app2", now - 10_000L, 12_000L, true),
            searchEvent("se-late", key, "app1", now - 20_000L),
        )
        val pb = session("pb-401", key, epKey, now - 15_000L, activeMs = 180_000L, completion = "COMPLETED").copy(
            editionKey = "ed:web-stream",
            lastSpeed = 1.5f,
            intervals = listOf(
                WatchedInterval(
                    50_000L,
                    100_000L,
                    visitCount = 3,
                    realWorldWatchMs = 100_000L,
                    editionKey = "ed:web-stream",
                ),
            ),
        )
        val tl = EpisodeTimeline(
            canonicalAnimeKey = key,
            localAnimeId = 401L,
            episodeKey = epKey,
            localEpisodeId = 1L,
            editionKey = "ed:web-stream",
            sourceId = 17L,
            episodeDurationMs = 240_000L,
            intervals = pb.intervals,
            uniqueCoverageMs = 50_000L,
            activeWatchMs = 180_000L,
            sessionCount = 1,
            completed = true,
        )
        val inp = AnimeBehaviourSenseInput(
            canonicalAnimeKey = key,
            animeFeatures = AnimeBehaviouralFeatures(
                canonicalAnimeKey = key,
                detailsVisitCount = 1,
                searchRelatedVisitCount = 1,
                episodesStarted = 1,
                episodesCompleted = 1,
                isFavorite = true,
                explicitReaction = "DISLIKE",
                evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
            ),
            events = outOfOrderEvents,
            sessions = listOf(pb),
            timelines = listOf(tl),
            content = contentWithOtherEdition,
        )

        // Sparse cold-start baseline has conservative low confidence
        val coldBaseline = engine.computeBaseline(listOf(inp))
        coldBaseline.baselineConfidence shouldBeLessThan 0.35f

        val out = engine.analyzeAnime(inp, coldBaseline)
        // Out-of-order + duplicate events deduplicated properly
        val seqEvents = out.sequences.flatMap { it.eventIds }
        seqEvents.distinct().size shouldBe seqEvents.size
        // Conflicting favorite + DISLIKE remains AMBIGUOUS
        out.evidences.any {
            it.isExplicit &&
                it.direction == EvidenceDirection.AMBIGUOUS &&
                it.contradictoryObservationCount > 0
        } shouldBe true
        // Unaligned edition replay is NOT attached to sc-other-ed, preserved as UNKNOWN_ALIGNMENT
        out.evidences.none { it.sceneId == "sc-other-ed" } shouldBe true
        out.unresolvedObservations.any { it.episodeKey == epKey && it.reason == "UNKNOWN_ALIGNMENT" } shouldBe true
    }

    private fun buildEvaluationSuite(): List<LabeledBehaviouralScenario> {
        val t0 = now - 20L * 86_400_000L
        return listOf(
            // 1. Repeated search without playback -> curiosity only (Fixed weights fail!)
            LabeledBehaviouralScenario(
                "sc-search-curiosity",
                "Searched 3x, never watched",
                AnimeBehaviourSenseInput(
                    "anilist:301",
                    AnimeBehaviouralFeatures(
                        "anilist:301",
                        detailsVisitCount = 3,
                        searchRelatedVisitCount = 3,
                        searchRecurrenceSessions = 3,
                    ),
                    listOf(
                        searchEvent("s1", "anilist:301", "a1", t0),
                        searchEvent("s2", "anilist:301", "a2", t0 + 86_400_000L),
                        searchEvent("s3", "anilist:301", "a3", t0 + 2 * 86_400_000L),
                    ),
                    emptyList(),
                    emptyList(),
                ),
                ScenarioGroundTruthPolarity.CURIOSITY_ONLY,
                timestampUtcMs = t0,
            ),
            // 2. Buffering abandonment -> ambiguous/confounder (Fixed/isolated fail!)
            LabeledBehaviouralScenario(
                "sc-buffer-abandon",
                "Abandoned due to buffering",
                AnimeBehaviourSenseInput(
                    "anilist:302",
                    AnimeBehaviouralFeatures(
                        "anilist:302",
                        playbackSessionCount = 1,
                        episodesStarted = 1,
                        technicalFailureCount = 2,
                        hasExplicitDropSignal = true,
                        watchLifecycleState =
                        WatchLifecycleState.EXPLICIT_DROPPED,
                    ),
                    emptyList(),
                    listOf(
                        session(
                            "pb302", "anilist:302", "ep:1", t0 + 10_000L, 15_000L, bufferingMs = 45_000L,
                            bufferCount = 5, completion = "ERROR", err = TechnicalErrorCategory.NETWORK_TIMEOUT,
                        ),
                    ),
                    listOf(
                        EpisodeTimeline(
                            "anilist:302", 302L, "ep:1", 1L, "ed:1", 17L, 1_440_000L,
                            activeWatchMs = 15_000L, sessionCount = 1,
                        ),
                    ),
                ),
                ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED,
                expectedIsTechnicalConfounder = true,
                timestampUtcMs = t0 + 10_000L,
            ),
            // 3. Partial inactivity -> ambiguous (Isolated heuristic mistakes for negative!)
            LabeledBehaviouralScenario(
                "sc-partial-inactive",
                "Watched 1 partial episode, paused months",
                AnimeBehaviourSenseInput(
                    "anilist:303",
                    AnimeBehaviouralFeatures(
                        "anilist:303",
                        episodesStarted = 1,
                        episodesCompleted = 0,
                        watchLifecycleState = WatchLifecycleState.INACTIVE_UNFINISHED,
                    ),
                    emptyList(),
                    listOf(session("pb303", "anilist:303", "ep:1", t0 + 20_000L, 600_000L, completion = "PARTIAL")),
                    listOf(
                        EpisodeTimeline(
                            "anilist:303", 303L, "ep:1", 1L, "ed:1", 17L, 1_440_000L,
                            activeWatchMs = 600_000L, sessionCount = 1,
                        ),
                    ),
                ),
                ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED,
                timestampUtcMs = t0 + 20_000L,
            ),
            // 4. Genuine rewatch -> positive
            LabeledBehaviouralScenario(
                "sc-rewatch-pos",
                "Completed & rewatched",
                AnimeBehaviourSenseInput(
                    "anilist:304",
                    AnimeBehaviouralFeatures(
                        "anilist:304",
                        episodesStarted = 2,
                        episodesCompleted = 2,
                        rewatchCount = 1,
                        evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
                    ),
                    emptyList(),
                    listOf(
                        session("pb304a", "anilist:304", "ep:1", t0 + 30_000L, 1_400_000L, "COMPLETED"),
                        session("pb304b", "anilist:304", "ep:2", t0 + 40_000L, 1_400_000L, "COMPLETED"),
                        session("pb304c", "anilist:304", "ep:1", t0 + 50_000L, 1_000_000L, "COMPLETED"),
                    ),
                    listOf(
                        EpisodeTimeline(
                            "anilist:304", 304L, "ep:1", 1L, "ed:1", 17L, 1_440_000L,
                            activeWatchMs = 2_400_000L, sessionCount = 2, rewatchCount = 1, completed = true,
                        ),
                        EpisodeTimeline(
                            "anilist:304", 304L, "ep:2", 2L, "ed:1", 17L, 1_440_000L,
                            activeWatchMs = 1_400_000L, sessionCount = 1, completed = true,
                        ),
                    ),
                ),
                ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE,
                timestampUtcMs = t0 + 50_000L,
            ),
            // 5. Explicit clean drop -> negative
            LabeledBehaviouralScenario(
                "sc-clean-drop",
                "Explicitly dropped without errors",
                AnimeBehaviourSenseInput(
                    "anilist:305",
                    AnimeBehaviouralFeatures(
                        "anilist:305",
                        detailsVisitCount = 4,
                        episodesStarted = 2,
                        episodesCompleted = 1,
                        hasExplicitDropSignal = true,
                        watchLifecycleState =
                        WatchLifecycleState.EXPLICIT_DROPPED,
                        evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
                    ),
                    emptyList(),
                    listOf(session("pb305", "anilist:305", "ep:1", t0 + 60_000L, 1_400_000L, "COMPLETED")),
                    listOf(
                        EpisodeTimeline(
                            "anilist:305", 305L, "ep:1", 1L, "ed:1", 17L, 1_440_000L,
                            activeWatchMs = 1_400_000L, sessionCount = 1, completed = true,
                        ),
                    ),
                ),
                ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE,
                timestampUtcMs = t0 + 60_000L,
            ),
            // 6. Currently airing completed available episodes -> positive
            LabeledBehaviouralScenario(
                "sc-airing-pos",
                "Completed all 2 available episodes of airing show",
                AnimeBehaviourSenseInput(
                    "anilist:306",
                    AnimeBehaviouralFeatures(
                        "anilist:306",
                        episodesStarted = 2,
                        episodesCompleted = 2,
                        evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
                    ),
                    emptyList(),
                    listOf(
                        session("pb306a", "anilist:306", "ep:1", t0 + 70_000L, 1_400_000L, "COMPLETED"),
                        session("pb306b", "anilist:306", "ep:2", t0 + 80_000L, 1_400_000L, "COMPLETED"),
                    ),
                    listOf(
                        EpisodeTimeline(
                            "anilist:306", 306L, "ep:1", 1L, "ed:1", 17L, 1_440_000L,
                            activeWatchMs = 1_400_000L, sessionCount = 1, completed = true,
                        ),
                        EpisodeTimeline(
                            "anilist:306", 306L, "ep:2", 2L, "ed:1", 17L, 1_440_000L,
                            activeWatchMs = 1_400_000L, sessionCount = 1, completed = true,
                        ),
                    ),
                    isCurrentlyAiring = true,
                    availableEpisodesCount = 2,
                ),
                ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE,
                timestampUtcMs = t0 + 80_000L,
            ),
            // 7. Explicit positive rating -> positive
            LabeledBehaviouralScenario(
                "sc-explicit-like",
                "High explicit score 90%",
                AnimeBehaviourSenseInput(
                    "anilist:307",
                    AnimeBehaviouralFeatures(
                        "anilist:307",
                        explicitRatingNormalized = 0.90,
                        evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
                    ),
                    emptyList(),
                    emptyList(),
                    emptyList(),
                ),
                ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE,
                timestampUtcMs = t0 + 90_000L,
            ),
            // 8. Explicit negative rating -> negative
            LabeledBehaviouralScenario(
                "sc-explicit-dislike",
                "Low explicit score 20%",
                AnimeBehaviourSenseInput(
                    "anilist:308",
                    AnimeBehaviouralFeatures(
                        "anilist:308",
                        explicitRatingNormalized = 0.20,
                        evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
                    ),
                    emptyList(),
                    emptyList(),
                    emptyList(),
                ),
                ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE,
                timestampUtcMs = t0 + 100_000L,
            ),
            // 9. Details revisits without playback -> curiosity only (Fixed weights fail!)
            LabeledBehaviouralScenario(
                "sc-details-revisit",
                "Visited details 4 times without playback",
                AnimeBehaviourSenseInput(
                    "anilist:309",
                    AnimeBehaviouralFeatures(
                        "anilist:309",
                        detailsVisitCount = 4,
                        activeDetailsDwellMs = 60_000L,
                        visitsWithoutPlayback = 4,
                    ),
                    listOf(
                        detailsEndEvent("d1", "anilist:309", "a1", t0 + 110_000L, 15_000L, false),
                        detailsEndEvent("d2", "anilist:309", "a2", t0 + 120_000L, 15_000L, false),
                        detailsEndEvent("d3", "anilist:309", "a3", t0 + 130_000L, 15_000L, false),
                        detailsEndEvent("d4", "anilist:309", "a4", t0 + 140_000L, 15_000L, false),
                    ),
                    emptyList(),
                    emptyList(),
                ),
                ScenarioGroundTruthPolarity.CURIOSITY_ONLY,
                timestampUtcMs = t0 + 140_000L,
            ),
            // 10. Decoder error short session -> confounded/ambiguous
            LabeledBehaviouralScenario(
                "sc-decoder-error",
                "Decoder failed immediately",
                AnimeBehaviourSenseInput(
                    "anilist:310",
                    AnimeBehaviouralFeatures("anilist:310", episodesStarted = 1, technicalFailureCount = 1),
                    emptyList(),
                    listOf(
                        session(
                            "pb310",
                            "anilist:310",
                            "ep:1",
                            t0 + 150_000L,
                            5_000L,
                            completion = "ERROR",
                            err = TechnicalErrorCategory.DECODER_ERROR,
                        ),
                    ),
                    listOf(
                        EpisodeTimeline(
                            "anilist:310", 310L, "ep:1", 1L, "ed:1", 17L, 1_440_000L,
                            activeWatchMs = 5_000L, sessionCount = 1,
                        ),
                    ),
                ),
                ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED,
                expectedIsTechnicalConfounder = true,
                timestampUtcMs = t0 + 150_000L,
            ),
        )
    }

    private fun searchEvent(id: String, animeKey: String, appSession: String, ts: Long) = YtieEventEnvelope(
        eventId = id,
        eventType = YtieEventType.SEARCH_RESULT_SELECTED,
        occurredAtUtcMs = ts,
        timezoneOffsetMinutes = 0,
        timezoneId = "UTC",
        elapsedRealtimeMs = 100L,
        appSessionId = appSession,
        canonicalAnimeKey = animeKey,
        originScreen = YtieScreenContext.SEARCH.name,
        origin = EventOrigin.USER,
        payload = YtieEventPayload.Search("result_selected", selectedRank = 0),
    )

    private fun detailsEndEvent(
        id: String,
        animeKey: String,
        appSession: String,
        ts: Long,
        dwellMs: Long,
        converted: Boolean,
        interacted: Boolean = true,
    ) = YtieEventEnvelope(
        eventId = id,
        eventType = YtieEventType.DETAILS_VISIT_END,
        occurredAtUtcMs = ts,
        timezoneOffsetMinutes = 0,
        timezoneId = "UTC",
        elapsedRealtimeMs = 200L,
        appSessionId = appSession,
        canonicalAnimeKey = animeKey,
        originScreen = YtieScreenContext.ANIME_DETAILS.name,
        origin = EventOrigin.USER,
        payload = YtieEventPayload.DetailsVisit(
            action = "visit_end",
            navigationOrigin = "search",
            dwellActiveMs = dwellMs,
            dwellWallMs = dwellMs,
            synopsisExpanded = interacted,
            convertedToPlayback = converted,
        ),
    )

    private fun session(
        id: String,
        animeKey: String,
        epKey: String,
        start: Long,
        activeMs: Long,
        completion: String,
        bufferingMs: Long = 0L,
        bufferCount: Int = 0,
        err: TechnicalErrorCategory = TechnicalErrorCategory.NONE,
        sourceId: Long = 17L,
    ) = PlaybackSessionRecord(
        playbackSessionId = id,
        appSessionId = "app-$id",
        canonicalAnimeKey = animeKey,
        localAnimeId = 1L,
        anilistId = 1,
        episodeKey = epKey,
        localEpisodeId = 1L,
        sourceId = sourceId,
        editionKey = "ed:1",
        startedAtUtcMs = start,
        endedAtUtcMs = start + activeMs,
        startedMonotonicMs = 1_000L,
        endedMonotonicMs = 1_000L + activeMs,
        initialPositionMs = 0L,
        finalPositionMs = activeMs,
        episodeDurationMs = 1_440_000L,
        activeWatchMs = activeMs,
        mediaConsumedMs = activeMs,
        pausedMs = 0L,
        bufferingMs = bufferingMs,
        pipMs = 0L,
        wallClockMs = activeMs + bufferingMs,
        completionState = completion,
        errorCategory = err,
        bufferCount = bufferCount,
    )

    private fun obs(featureId: String, dim: TaxonomyDimension, rel: Float, conf: Float) = ContentFeatureObservation(
        featureId = featureId,
        dimension = dim,
        relevance = rel,
        confidence = conf,
        provenance = MetadataProvenance(
            sourceId = "test",
            originKind = MetadataOriginKind.PROVIDER_STRUCTURED,
            extractionMethod = ExtractionMethod.STRUCTURED_TAG_MAP,
            lastRefreshedUtcMs = now,
            applicableLevel = ContentLevel.ANIME,
        ),
    )

    private fun sampleContent(
        key: String,
        featureIds: List<String>,
        totalEpisodes: Int = 12,
    ): HierarchicalAnimeContent {
        val features = featureIds.map { fid ->
            val dim = when {
                fid.startsWith("genre.") -> TaxonomyDimension.GENRE
                fid.startsWith("scene.") -> TaxonomyDimension.SCENE_CHARACTERISTIC
                else -> TaxonomyDimension.NARRATIVE_THEME
            }
            obs(fid, dim, 0.85f, 0.90f)
        }
        return HierarchicalAnimeContent(
            anime = AnimeContentProfile(
                canonicalAnimeKey = key,
                identity = CanonicalAnimeIdentity(key),
                preferredTitle = "Show $key",
                episodeCount = totalEpisodes,
                features = features,
                lastRefreshedUtcMs = now,
            ),
        )
    }
}
