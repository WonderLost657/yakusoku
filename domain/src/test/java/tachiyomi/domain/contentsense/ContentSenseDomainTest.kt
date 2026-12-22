package tachiyomi.domain.contentsense

import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.contentsense.model.AlignmentAnchor
import tachiyomi.domain.contentsense.model.AlignmentStrategy
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.contentsense.model.CanonicalAnimeIdentity
import tachiyomi.domain.contentsense.model.CharacterRole
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentIdentityResolver
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.EditionTimelineAlignment
import tachiyomi.domain.contentsense.model.EpisodeContentProfile
import tachiyomi.domain.contentsense.model.ExtractionMethod
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.IdentityMatchConfidence
import tachiyomi.domain.contentsense.model.IdentityResolutionResult
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.MetadataProvenance
import tachiyomi.domain.contentsense.model.ObservedInteractionKind
import tachiyomi.domain.contentsense.model.SceneContentAnnotation
import tachiyomi.domain.contentsense.model.SceneType
import tachiyomi.domain.contentsense.model.SeasonAdaptationType
import tachiyomi.domain.contentsense.model.StoryArcProfile
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.contentsense.model.TimelineAlignmentEngine
import tachiyomi.domain.contentsense.model.UnanalyzableReason
import tachiyomi.domain.contentsense.service.BehaviourContentAttachmentService
import tachiyomi.domain.contentsense.service.ContentSenseEvaluator
import tachiyomi.domain.contentsense.service.LabeledContentExample
import tachiyomi.domain.contentsense.service.RawStructuredTag
import tachiyomi.domain.contentsense.service.SceneAnnotationIngestor
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.contentsense.service.UserSceneAnnotationInput
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.EvidenceQuality
import tachiyomi.domain.ytie.model.PauseObservation
import tachiyomi.domain.ytie.model.SeekDirection
import tachiyomi.domain.ytie.model.SeekObservation
import tachiyomi.domain.ytie.model.WatchedInterval

class ContentSenseDomainTest {

    private val extractor = SemanticFeatureExtractor { 1_700_000_000_000L }
    private val sceneIngestor = SceneAnnotationIngestor { 1_700_000_000_000L }
    private val attachmentService = BehaviourContentAttachmentService(nowUtcMs = { 1_700_000_000_000L })

    @Test
    fun `taxonomy normalization resolves synonyms, parent-child hierarchy, and related features`() {
        val f1 = ContentTaxonomyRegistry.resolveTag("Court Intrigue")!!
        f1.id shouldBe "theme.political_intrigue"
        f1.dimension shouldBe TaxonomyDimension.NARRATIVE_THEME

        val kingdom = ContentTaxonomyRegistry.resolveTag("nation building")!!
        kingdom.id shouldBe "theme.kingdom_building"
        ContentTaxonomyRegistry.ancestorsOf(kingdom.id).map { it.id } shouldContain "theme.political_intrigue"
        ContentTaxonomyRegistry.descendantsOf("theme.political_intrigue").map { it.id } shouldContain
            "theme.kingdom_building"
        ContentTaxonomyRegistry.relatedOf(kingdom.id).map { it.id } shouldContain "theme.leadership"

        val mastermind = ContentTaxonomyRegistry.resolveTag("tactician")!!
        mastermind.id shouldBe "char.strategic_mastermind"
        ContentTaxonomyRegistry.ancestorsOf(mastermind.id).map { it.id } shouldContain "char.intelligent_protagonist"
    }

    @Test
    fun `provenance keeps relevance separate from confidence and detects contradictions`() {
        val structured = ContentFeatureObservation(
            featureId = "theme.political_intrigue",
            dimension = TaxonomyDimension.NARRATIVE_THEME,
            relevance = 0.85f,
            confidence = 0.92f,
            presenceState = FeaturePresenceState.PRESENT,
            provenance = MetadataProvenance(
                "anilist",
                MetadataOriginKind.PROVIDER_STRUCTURED,
                ExtractionMethod.STRUCTURED_TAG_MAP,
                1,
                100L,
                ContentLevel.ANIME,
                "tag:Politics",
            ),
        )
        val negatedText = ContentFeatureObservation(
            featureId = "theme.political_intrigue",
            dimension = TaxonomyDimension.NARRATIVE_THEME,
            relevance = 0.0f,
            confidence = 0.65f,
            presenceState = FeaturePresenceState.NEGATED_IN_TEXT,
            provenance = MetadataProvenance(
                "synopsis_rule",
                MetadataOriginKind.DETERMINISTIC_EXTRACTED,
                ExtractionMethod.PHRASE_PATTERN_RULE,
                1,
                100L,
                ContentLevel.ANIME,
                "synopsis",
            ),
        )
        val merged = ContentFeatureObservation.consolidate(listOf(structured, negatedText)).single()
        merged.hasContradiction shouldBe true
        merged.confidence shouldBe (0.92f * 0.70f)
        merged.contradictorySourceRefs shouldContain "synopsis"
    }

    @Test
    fun `semantic extractor handles negation, uncertainty, single-mention gating, and character roles`() {
        val text = """
            In a royal palace torn by court intrigue, a genius strategist orchestrates a long-term plan.
            Unlike typical heroes, he is not an overpowered protagonist and avoids mindless brawling.
            Rumored to be a ruthless anti-hero, he operates in the shadows.
            He relies on verbal sparring and negotiation with rivals.
            A single passing mention of school does not make this a school show.
        """.trimIndent()

        val extracted = extractor.extractFromText(text, sourceId = "anilist_desc", level = ContentLevel.ANIME)
        val presentIds = extracted.filter { it.presenceState == FeaturePresenceState.PRESENT }.map { it.featureId }
        val uncertainIds = extracted.filter { it.presenceState == FeaturePresenceState.UNCERTAIN }.map { it.featureId }
        val negatedIds = extracted.filter {
            it.presenceState == FeaturePresenceState.NEGATED_IN_TEXT
        }.map { it.featureId }

        presentIds shouldContain "theme.political_intrigue"
        presentIds shouldContain "char.intelligent_protagonist"
        presentIds shouldContain "char.strategic_mastermind"
        presentIds shouldContain "story.long_term_planning"
        presentIds shouldContain "story.dialogue_driven"
        uncertainIds shouldContain "char.morally_ambiguous_protagonist"
        presentIds shouldNotContain "char.overpowered_protagonist"
        negatedIds shouldContain "char.overpowered_protagonist"
        // Single passing mention of "school" is gated out!
        presentIds shouldNotContain "setting.school"

        // Character role check: protagonist traits are NOT assigned to background characters
        val bgChar = extractor.extractCharacterProfile(
            characterId = "c2",
            canonicalAnimeKey = "anilist:1",
            name = "Side Clerk",
            alternativeNames = emptyList(),
            rawRole = "BACKGROUND",
            description = "Works alongside a genius strategist and overpowered protagonist.",
            sourceId = "anilist",
        )
        bgChar.role shouldBe CharacterRole.BACKGROUND
        bgChar.traits.map { it.featureId } shouldNotContain "char.overpowered_protagonist"
    }

    @Test
    fun `canonical identity prevents merging distinct seasons, movies, and remakes and marks ambiguity`() {
        val season2Anime = Anime.create().copy(id = 10L, source = 1L, url = "/a/s2", title = "Kingdom Season 2")
        val s1Candidate = sampleAnilistMedia(id = 101, title = "Kingdom", format = "TV", year = 2012, episodes = 38)
        val s2Candidate =
            sampleAnilistMedia(id = 102, title = "Kingdom 2nd Season", format = "TV", year = 2013, episodes = 39)
        val movieCandidate =
            sampleAnilistMedia(id = 103, title = "Kingdom: The Movie", format = "MOVIE", year = 2019, episodes = 1)

        val resolved = ContentIdentityResolver.resolveWithAnilistCandidates(
            season2Anime,
            listOf(s1Candidate, s2Candidate, movieCandidate),
        )
        (resolved is IdentityResolutionResult.Confirmed) shouldBe true
        val confirmed = (resolved as IdentityResolutionResult.Confirmed).identity
        confirmed.anilistId shouldBe 102
        confirmed.canonicalAnimeKey shouldBe "anilist:102"

        // Ambiguous remake vs original without year/remake marker -> explicitly Uncertain!
        val baseAnime = Anime.create().copy(id = 11L, source = 1L, url = "/a/fma", title = "Fullmetal Alchemist")
        val orig =
            sampleAnilistMedia(id = 121, title = "Fullmetal Alchemist", format = "TV", year = 2003, episodes = 51)
        val remake =
            sampleAnilistMedia(id = 122, title = "Fullmetal Alchemist", format = "TV", year = 2009, episodes = 64)
        val ambiguous = ContentIdentityResolver.resolveWithAnilistCandidates(baseAnime, listOf(orig, remake))
        (ambiguous is IdentityResolutionResult.Uncertain) shouldBe true
        (ambiguous as IdentityResolutionResult.Uncertain).fallbackIdentity.isUncertain shouldBe true
        ambiguous.fallbackIdentity.matchConfidence shouldBe IdentityMatchConfidence.UNCERTAIN_AMBIGUOUS

        // Distinct season guard blocks Season 1 matching Season 3
        ContentIdentityResolver.areDistinctInstallments(
            "Attack on Titan",
            listOf("Attack on Titan Season 3"),
            "TV",
            2018,
        ) shouldBe
            true
        ContentIdentityResolver.areDistinctInstallments(
            "Fullmetal Alchemist",
            listOf("Fullmetal Alchemist: Brotherhood"),
            "TV",
            2009,
        ) shouldBe
            true
    }

    @Test
    fun `timeline alignment supports exact, offset, piecewise, and blocks unverified editions`() {
        // 1. Exact edition match
        val exact = TimelineAlignmentEngine.alignInterval(100_000L, 160_000L, "ed:sub", "ed:sub")
        exact.canAttachToScene shouldBe true
        exact.strategy shouldBe AlignmentStrategy.EXACT_EDITION_MATCH
        exact.confidence shouldBe 1.0f

        // 2. Different edition WITHOUT mapping even when durations are identical -> must NOT align to scene!
        val unmapped = TimelineAlignmentEngine.alignInterval(
            observedStartMs = 100_000L,
            observedEndMs = 160_000L,
            observedEditionKey = "ed:dub",
            referenceEditionKey = "ed:sub",
            alignment = null,
            observedDurationMs = 1_440_000L,
            referenceDurationMs = 1_440_000L,
        )
        unmapped.canAttachToScene shouldBe false
        unmapped.strategy shouldBe AlignmentStrategy.UNKNOWN_ALIGNMENT

        // 3. Incompatible edition duration mismatch
        val incompatible = TimelineAlignmentEngine.alignInterval(
            observedStartMs = 100_000L,
            observedEndMs = 160_000L,
            observedEditionKey = "ed:recut",
            referenceEditionKey = "ed:sub",
            alignment = null,
            observedDurationMs = 1_200_000L,
            referenceDurationMs = 1_440_000L,
        )
        incompatible.canAttachToScene shouldBe false
        incompatible.strategy shouldBe AlignmentStrategy.INCOMPATIBLE_EDITION

        // 4. Verified constant offset (+90s OP shift)
        val offsetAlign = EditionTimelineAlignment(
            alignmentId = "al:1",
            canonicalAnimeKey = "anilist:1",
            episodeKey = "ep:1",
            observedEditionKey = "ed:no_op",
            referenceEditionKey = "ed:tv",
            strategy = AlignmentStrategy.KNOWN_CONSTANT_OFFSET,
            offsetMs = 90_000L,
            confidence = 0.88f,
        )
        val shifted = TimelineAlignmentEngine.alignInterval(10_000L, 40_000L, "ed:no_op", "ed:tv", offsetAlign)
        shifted.canAttachToScene shouldBe true
        shifted.referenceStartMs shouldBe 100_000L
        shifted.referenceEndMs shouldBe 130_000L

        // 5. Piecewise linear mapping across anchors
        val piecewiseAlign = EditionTimelineAlignment(
            alignmentId = "al:2",
            canonicalAnimeKey = "anilist:1",
            episodeKey = "ep:1",
            observedEditionKey = "ed:dub",
            referenceEditionKey = "ed:sub",
            strategy = AlignmentStrategy.PIECEWISE_LINEAR_MAPPING,
            piecewiseAnchors = listOf(
                AlignmentAnchor(0L, 0L, "start"),
                AlignmentAnchor(90_000L, 120_000L, "post_op"),
                AlignmentAnchor(1_290_000L, 1_320_000L, "pre_ed"),
            ),
            confidence = 0.90f,
        )
        val pw = TimelineAlignmentEngine.alignInterval(45_000L, 90_000L, "ed:dub", "ed:sub", piecewiseAlign)
        pw.canAttachToScene shouldBe true
        pw.referenceStartMs shouldBe 60_000L
        pw.referenceEndMs shouldBe 120_000L
    }

    @Test
    fun `scene ingestion parses subtitles without keeping raw text and honours interval validation`() {
        val srt = """
            1
            00:01:30,000 --> 00:01:35,000
            Let's negotiate the terms of this treaty and reach a compromise.

            2
            00:01:36,000 --> 00:01:42,000
            Our alliance offer stands if you accept these conditions.
        """.trimIndent()

        val scenes = sceneIngestor.parseSubtitlesToScenes(
            canonicalAnimeKey = "anilist:50",
            episodeKey = "ep:50:1",
            referenceEditionKey = "ed:sub",
            subtitleContent = srt,
            formatHint = "srt",
        )
        scenes shouldHaveSize 1
        val scene = scenes.single()
        scene.isValidInterval shouldBe true
        scene.startPositionMs shouldBe 90_000L
        scene.endPositionMs shouldBe 102_000L
        scene.sceneType shouldBe SceneType.NEGOTIATION
        scene.dialogueDerivedFeatures.map { it.featureId } shouldContain "scene.negotiation"

        // Invalid reversed user annotation interval is rejected
        val invalid = sceneIngestor.ingestUserAnnotations(
            canonicalAnimeKey = "anilist:50",
            episodeKey = "ep:50:1",
            referenceEditionKey = "ed:sub",
            inputs = listOf(UserSceneAnnotationInput(startPositionMs = 50_000L, endPositionMs = 40_000L)),
        )
        invalid.shouldBeEmpty()
    }

    @Test
    fun `behaviour attachment answers all six neutral queries and isolates missing metadata or unaligned scenes`() {
        val animeKey = "anilist:999"
        val ep1Key = "ep:999:1"
        val ep2Key = "ep:999:2"
        val animeFeaturesObs = extractor.extractFromStructuredTags(
            listOf(RawStructuredTag("Politics", 90), RawStructuredTag("Psychological", 80)),
            sourceId = "anilist",
        )
        val ep1FeaturesObs = extractor.extractFromText(
            "A tense treaty negotiation using clever countermeasures and diplomatic tactics.",
            sourceId = "ep_summary",
            level = ContentLevel.EPISODE,
        )
        val scene1 = SceneContentAnnotation(
            sceneId = "sc:1",
            canonicalAnimeKey = animeKey,
            episodeKey = ep1Key,
            referenceEditionKey = "ed:sub",
            startPositionMs = 120_000L,
            endPositionMs = 240_000L,
            sceneType = SceneType.NEGOTIATION,
            annotationConfidence = 0.88f,
            originKind = MetadataOriginKind.USER_ANNOTATION,
        )
        val content = HierarchicalAnimeContent(
            anime = AnimeContentProfile(
                canonicalAnimeKey = animeKey,
                identity = CanonicalAnimeIdentity(canonicalAnimeKey = animeKey, anilistId = 999),
                preferredTitle = "Legend of Strategists",
                genres = listOf("Drama"),
                features = animeFeaturesObs,
                sparseFeatureVector = extractor.buildSparseVector(animeFeaturesObs),
            ),
            storyArcs = listOf(
                StoryArcProfile(
                    arcId = "arc:1",
                    canonicalAnimeKey = animeKey,
                    title = "Capital Treaty Arc",
                    startEpisodeNumber = 1.0,
                    endEpisodeNumber = 4.0,
                    episodeKeys = listOf(ep1Key, ep2Key),
                    isSpoilerSensitive = false,
                ),
            ),
            episodes = listOf(
                EpisodeContentProfile(
                    episodeKey = ep1Key,
                    canonicalAnimeKey = animeKey,
                    episodeNumber = 1.0,
                    title = "The Envoy",
                    features = ep1FeaturesObs,
                    originKind = MetadataOriginKind.DETERMINISTIC_EXTRACTED,
                    confidence = 0.75f,
                ),
            ),
            scenes = listOf(scene1),
        )

        val behFeatures = AnimeBehaviouralFeatures(
            canonicalAnimeKey = animeKey,
            detailsVisitCount = 4,
            playbackSessionCount = 3,
            rewatchCount = 1,
            evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
        )
        val ep1Timeline = EpisodeTimeline(
            canonicalAnimeKey = animeKey,
            localAnimeId = 1L,
            episodeKey = ep1Key,
            localEpisodeId = 10L,
            editionKey = "ed:sub",
            sourceId = 17L,
            episodeDurationMs = 1_440_000L,
            intervals = listOf(
                WatchedInterval(120_000L, 240_000L, visitCount = 2, realWorldWatchMs = 240_000L, editionKey = "ed:sub"),
            ),
            pauses = listOf(PauseObservation(150_000L, 5_000L, 1000L)),
            seeks = listOf(SeekObservation(200_000L, 130_000L, SeekDirection.BACKWARD, 2000L)),
            rewatchCount = 1,
            completed = true,
        )
        // Episode 2 uses a different edition without scenes -> must report MISSING_SCENE_METADATA
        val ep2Timeline = EpisodeTimeline(
            canonicalAnimeKey = animeKey,
            localAnimeId = 1L,
            episodeKey = ep2Key,
            localEpisodeId = 11L,
            editionKey = "ed:dub",
            sourceId = 17L,
            episodeDurationMs = 1_440_000L,
            intervals = listOf(
                WatchedInterval(0L, 300_000L, visitCount = 1, realWorldWatchMs = 300_000L, editionKey = "ed:dub"),
            ),
        )

        val analysis = attachmentService.attachForAnime(content, behFeatures, listOf(ep1Timeline, ep2Timeline))
        analysis.attachments.any {
            it.contentLevel == ContentLevel.SCENE &&
                it.sceneId == "sc:1" &&
                it.contentFeatureId == "scene.negotiation"
        } shouldBe
            true
        analysis.attachments.any { it.contentLevel == ContentLevel.EPISODE && it.episodeKey == ep1Key } shouldBe true
        analysis.attachments.any {
            it.contentLevel == ContentLevel.ANIME &&
                it.contentFeatureId == "theme.political_intrigue"
        } shouldBe
            true

        // Query 1: Most revisited anime features
        val revisited = attachmentService.queryMostRevisitedAnimeFeatures(listOf(behFeatures), analysis.attachments)
        revisited.map { it.featureId } shouldContain "theme.political_intrigue"

        // Query 2: Episode characteristics associated with repeated viewing
        val epRepeated = attachmentService.queryRepeatedViewingEpisodeFeatures(analysis.attachments)
        epRepeated.shouldHaveSize(epRepeated.size)
        epRepeated.map { it.featureId } shouldContain "story.tactical_problem_solving"

        // Query 3: Replayed interval features
        val replayed = attachmentService.queryFrequentlyReplayedIntervalFeatures(analysis.attachments)
        replayed.map { it.featureId } shouldContain "scene.negotiation"

        // Query 4: Scene overlapping a pause or seek
        val pauseScenes = attachmentService.queryScenesForPauseOrSeek(
            scenes = content.scenesForEpisode(ep1Key),
            observedEditionKey = "ed:sub",
            pause = ep1Timeline.pauses.first(),
        )
        pauseScenes.map { it.sceneId } shouldContain "sc:1"

        // Query 5: Recurring cross-experience features (requires >= 2 anime -> empty with 1 anime)
        attachmentService.queryRecurringCrossExperienceFeatures(
            analysis.attachments,
            minDistinctAnime = 2,
        ).shouldBeEmpty()
        attachmentService.queryRecurringCrossExperienceFeatures(
            analysis.attachments,
            minDistinctAnime = 1,
        ).isNotEmpty() shouldBe
            true

        // Query 6: Unanalyzable intervals explicitly reported
        val unanalyzable = attachmentService.queryUnanalyzableIntervals(analysis)
        unanalyzable.any { it.episodeKey == ep2Key && it.reason == UnanalyzableReason.MISSING_SCENE_METADATA } shouldBe
            true
    }

    @Test
    fun `semantic extraction evaluation compares deterministic vs sparse vs compact linear cleanly`() {
        val train = listOf(
            LabeledContentExample(
                "t1",
                "Empire Scheme",
                "Court intrigue and political machinations guide a ruthless anti-hero mastermind.",
                listOf("Drama"),
                expectedFeatureIds = setOf("theme.political_intrigue", "char.strategic_mastermind"),
            ),
            LabeledContentExample(
                "t2",
                "Nation Craft",
                "Kingdom building and economic trade route planning in a medieval kingdom.",
                listOf("Fantasy"),
                expectedFeatureIds = setOf("theme.kingdom_building", "theme.economics_trade"),
            ),
            LabeledContentExample(
                "t3",
                "Mind Duel",
                "Psychological competition and battle of wits inside an elite academy.",
                listOf("Psychological"),
                expectedFeatureIds = setOf("theme.psychological_competition", "setting.school"),
            ),
            LabeledContentExample(
                "t4",
                "Quiet Trail",
                "A heartwarming healing journey across peaceful towns.",
                listOf("Slice of Life"),
                expectedFeatureIds = setOf("tone.wholesome_healing"),
            ),
        )
        val eval = listOf(
            LabeledContentExample(
                "e1",
                "Crown Tactics",
                "Political intrigue in the royal palace where a mastermind pulls the strings. He is not an overpowered protagonist.",
                genres = listOf("Drama"),
                tags = listOf(RawStructuredTag("Politics", 85)),
                expectedFeatureIds = setOf(
                    "genre.drama",
                    "theme.political_intrigue",
                    "char.strategic_mastermind",
                    "setting.political_institution",
                ),
                explicitlyAbsentFeatureIds = setOf("char.overpowered_protagonist"),
            ),
            LabeledContentExample(
                "e2",
                "Guild Ledger",
                "A merchant establishes trade route networks and nation building across a medieval kingdom.",
                genres = listOf("Fantasy"),
                expectedFeatureIds = setOf(
                    "genre.fantasy",
                    "theme.economics_trade",
                    "theme.kingdom_building",
                    "setting.medieval_fantasy",
                ),
            ),
        )

        val report = ContentSenseEvaluator.runComparativeFeasibilityExperiment(train, eval, extractor)
        report.deterministicMetrics.precision shouldBeGreaterThan 0.7f
        report.deterministicMetrics.negatedTrapAvoidanceRate shouldBe 1.0f
        report.deploymentDecision shouldBe "RETAIN_DETERMINISTIC_PRIMARY"
        report.estimatedApkDeltaBytes shouldBe 0L
        report.runtimeDependencyAdded shouldBe false
    }

    private fun sampleAnilistMedia(
        id: Int,
        title: String,
        format: String,
        year: Int,
        episodes: Int,
    ) = AnilistMedia(
        id = id,
        idMal = null,
        preferredTitle = title,
        romajiTitle = title,
        englishTitle = title,
        nativeTitle = null,
        synonyms = emptyList(),
        description = null,
        status = 2,
        episodes = episodes,
        seasonYear = year,
        coverImageUrl = null,
        bannerImageUrl = null,
        genres = emptyList(),
        format = format,
        averageScore = 80,
    )
}
