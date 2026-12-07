# YAKUSOKU TASTE INTELLIGENCE ENGINE (YTIE) — IMPLEMENTATION CHECKLIST

- Phase 1A Target: Comprehensive Behavioural Event Engine (local-first, privacy-controlled, non-destructive)
- Phase 1A Checkpoint: `02a0ed88a` (Hardened in `17fb4200a`)
- Phase 1B Target: ContentSense — Hierarchical Content Intelligence & Behaviour-to-Content Attachment
- Phase 1B Checkpoint: `4c305ec09`
- Phase 1C Target: BehaviourSense — Behavioural Interpretation & Confidence-Aware Preference Evidence

## Phase 1A — Behavioural Event Engine

- [x] 1. Existing infrastructure inspection (SQLDelight `AnimeDatabase`, Injekt DI, MPV player, Home/Discovery/Search/Anime/Browse screens, `FeedbackRepository`, `SyncManager`, `SettingsDataScreen`)
- [x] 2. Typed event contract, playback timeline reconstructor, and neutral feature models (`domain`: `tachiyomi.domain.ytie.*`)
- [x] 3. Persistent versioned event storage & non-destructive migration (`data`: `139.sqm`, `ytie_behavioural.sq`, `YtieEventRepositoryImpl`, legacy importer, portable export, deletion tombstones)
- [x] 4. Application & navigation session intelligence (`app`: `YtieBehaviouralEngine`, `ProcessLifecycleOwner`, unclean process-death recovery)
- [x] 5. Semantic interaction instrumentation (`HomeScreenModel`, `AnimeLibraryScreenModel`, `AnimeLibraryTab`, `ScheduleScreenModel`, `DiscoveryScreenModel`, `AnimeScreenModel`, `BrowseAnimeSourceScreenModel`, `BrowseAnimeSourceScreen`)
- [x] 6. Search & discovery instrumentation (`SearchScreenModel`, `DiscoveryScreenModel`, `HomeScreenModel` recommendation impressions & selections)
- [x] 7. Anime Details interaction intelligence (`AnimeScreenModel`, `AnimeScreen`, synopsis expansion, related anime, source switching, active dwell tracking)
- [x] 8. Comprehensive MPV playback event instrumentation (`PlayerActivity`, `PlayerViewModel`, `PlayerObserver`)
- [x] 9. Episode timeline & interval reconstruction (`EpisodeTimelineReconstructor`: watched intervals, seeks, pauses, buffering, speed-adjusted real vs media duration, PiP vs background, edition separation, coalesced checkpoint persistence)
- [x] 10. Library & explicit-feedback instrumentation (`FeedbackRepository`, `AnimeScreenModel` library/favorite/track/rating mutations, `AnimeTrackInfoDialog`)
- [x] 11. Deterministic behavioural feature extraction (`YtieFeatureExtractor`, `ContentSenseAttachment` interface)
- [x] 12. Privacy & user controls (`YtiePreferences`, `YtieBehaviouralDataControls` in `SettingsDataScreen`: enable/disable, query text opt-in, retention window, storage volume, export JSON, selective/full delete)
- [x] 13. Phase 1A reliability hardening (`140.sqm`, dual critical/standard queues preventing burst eviction of critical transitions, persistence failure retry & metrics, incomplete timeline markers on process death, race-safe disable/clear/delete)
- [x] 14. Migration, compatibility, event, playback, timeline, reliability & benchmark tests (`YtieTimelineAndFeatureTest`, `YtieEngineAndStorageTest`, `YtiePerformanceBenchmarkTest`)

## Phase 1B — ContentSense

- [x] 1. Existing metadata & identity audit (`AnilistMetadataService`, `AniZipEpisodeService`, `KitsuEpisodeService`, `FranchiseIdentity`, `animes`/`episodes`/`anime_relations`)
- [x] 2. Canonical content identity (`ContentIdentityResolver`: AniList/MAL/Kitsu/AniDB/provider keys, distinct season/sequel/remake/OVA/movie guards, explicit `Uncertain`/`Unresolved` states)
- [x] 3. Hierarchical 5-level content models (`AnimeContentProfile`, `CharacterContentProfile`, `StoryArcProfile`, `EpisodeContentProfile`, `SceneContentAnnotation`, `HierarchicalAnimeContent`)
- [x] 4. Extensible normalized content taxonomy (`ContentTaxonomyRegistry`: 70+ features across 8 dimensions, synonyms, parent-child hierarchy, related features, specificity, spoiler flags, unknown != absent)
- [x] 5. Metadata provenance & confidence (`MetadataProvenance`, `ContentFeatureObservation`, separate `relevance` vs `confidence`, contradiction detection, inferred vs verified separation)
- [x] 6. Authorized metadata acquisition extensions (`AnilistMetadataService.getContentSenseDetailsById` for scored tags/studios/characters/duration/season/source/isAdult; `AniZipEpisodeService` mappings; `KitsuEpisodeService` length metadata)
- [x] 7. Semantic feature extraction (`SemanticFeatureExtractor`: structured tag/genre mapping, negation & hedging guards, single-mention gating, character role filtering, L2 sparse vectors)
- [x] 8. Scene annotation infrastructure (`SceneAnnotationIngestor`: user scene annotations & `.srt`/`.vtt`/`.ass` cue parsing without persisting raw subtitle text; explicit `SceneType.UNKNOWN` fallback)
- [x] 9. Playback timeline alignment (`TimelineAlignmentEngine`: exact edition, verified constant offset, piecewise linear anchors, unknown/incompatible edition isolation)
- [x] 10. Behaviour-to-content evidence attachment (`BehaviourContentAttachmentService`: neutral attachment at finest reliable level + all 6 Section 15 queries + unanalyzable interval reporting)
- [x] 11. Controlled cache-aware enrichment pipeline & background worker (`ContentEnrichmentPipeline`, `ContentEnrichmentWorker`, prioritized queue, rate-limit handling, offline degradation, adult-content filtering)
- [x] 12. Versioned SQLDelight ContentSense storage & migration (`141.sqm`, `ytie_contentsense.sq`, `ContentSenseRepositoryImpl`, coupled deletion of behavioural attachments)
- [x] 13. Semantic extraction comparison & specialized model feasibility (`ContentSenseEvaluator`, `SparseTfIdfClassifier`, `CompactLinearMultilabelClassifier` benchmarked; deterministic primary retained with 0 B APK bloat)
- [x] 14. Domain, integration, migration, regression & performance tests (`ContentSenseDomainTest`, `ContentSenseIntegrationTest`, `ContentSenseBenchmarkTest`)
- [x] 15. Signed ARM64 debug APK build & verification (`app/build/outputs/apk/debug/`)

## Phase 1C — BehaviourSense

- [x] 1. Targeted infrastructure & reliability validation (queue ordering, retry ordering, idempotent aggregate updates, coalesced checkpoints, process death recovery, deletion while pending, memory bounds, batched dedup optimization)
- [x] 2. Versioned `PreferenceEvidence` & `PreferenceEvidenceLedger` contracts (`domain`: `tachiyomi.domain.behavioursense.model.*`)
- [x] 3. Behavioural sequence reconstruction & probabilistic interaction intent (`BehaviouralSequenceReconstructor`)
- [x] 4. Personal behavioural baselines with robust quantiles, format normalization & cold-start regularization (`PersonalBaselineEstimator`)
- [x] 5. Viewing continuity & recurring-interest analysis (`ContinuityAndInterestAnalyzer`, airing-aware & inactivity-safe)
- [x] 6. Rewatch, replay, pause, and seek interpretation (`PlaybackInteractionInterpreter`, OP/ED & dialogue-rewind separation)
- [x] 7. Technical confounder detection & playback-source separation (`TechnicalConfounderAnalyzer`)
- [x] 8. Content-aware evidence attachment & unknown scene preservation (`UnresolvedContentObservation`, non-duplicating backfill)
- [x] 9. Positive, conservative negative, contrastive, and bounded conditional preference evidence (`EvidenceScoringAndDeduplicationEngine`)
- [x] 10. Confidence estimation, completeness tracking, deduplication (`dedupGroupId`), and spoiler-safe explainability
- [x] 11. Versioned SQLDelight BehaviourSense storage & non-destructive migration (`142.sqm`, `ytie_behavioursense.sq`, `BehaviourSenseRepositoryImpl`)
- [x] 12. Incremental processing, backfill coordinator & playback-safe worker (`BehaviourSensePipeline`, `BehaviourSenseWorker`)
- [x] 13. Explicit user correction contracts & coupled deletion/reset compatibility (`PreferenceCorrectionRecord`, `YtieEventRepositoryImpl`)
- [x] 14. Evaluation suite & specialized model feasibility (`BehaviourSenseEvaluator`, `BehaviourSenseLinearClassifier` benchmarked; deterministic confidence-aware engine retained)
- [x] 15. Mandatory 24-scenario domain tests, migration, incremental backfill, and performance benchmarks (`BehaviourSenseDomainTest`, `BehaviourSenseIntegrationAndBenchmarkTest`)
- [x] 16. Signed ARM64 debug APK build & verification (`app/build/outputs/apk/debug/`)
