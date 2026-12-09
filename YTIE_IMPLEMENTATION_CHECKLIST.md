# YAKUSOKU TASTE INTELLIGENCE ENGINE (YTIE) — IMPLEMENTATION CHECKLIST

- Phase 1A Target: Comprehensive Behavioural Event Engine (local-first, privacy-controlled, non-destructive)
- Phase 1A Checkpoint: `02a0ed88a` (Hardened in `17fb4200a`)
- Phase 1B Target: ContentSense — Hierarchical Content Intelligence & Behaviour-to-Content Attachment
- Phase 1B Checkpoint: `4c305ec09`
- Phase 1C Target: BehaviourSense — Behavioural Interpretation & Confidence-Aware Preference Evidence
- Phase 1C Checkpoint: `d0575ac4c`
- Phase 1D Target: TasteFusion — Adaptive Multidimensional Entertainment Taste Profile
- Phase 1E Target: TasteRank — Production Statistical & Guarded Learned Recommendation Engine
- Phase 1E Checkpoint: `ee7692afd`
- Phase 1F Target: Intelligence Evaluation, Continuous Attribution, Calibration & Production Hardening
- Phase 1F Checkpoint: `b74740e74`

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

## Phase 1D — TasteFusion

- [x] 1. Targeted infrastructure inspection (`UserTasteProfile`, `PreferenceEvidenceLedger`, `BehaviourSensePipeline`, `ContentTaxonomyRegistry`, `FeedbackRepository`, `PlayerPreferences`, `YtieEventRepositoryImpl`)
- [x] 2. Versioned `TasteFusionProfile` unified contracts & Firebase Sync 2.0 compatible envelope (`domain`: `tachiyomi.domain.tastefusion.model.*`)
- [x] 3. Explicit vs inferred preference separation, hard exclusions & rejection watermarks (`ExplicitTastePreferences`, `RejectedInferenceWatermark`)
- [x] 4. Evidence-weighted Bayesian-inspired affinity estimation & heuristic confidence separation (`TasteFusionEngine`)
- [x] 5. Evidence independence, deduplication & per-anime logarithmic saturation (`EvidenceQualityAndIndependenceNormalizer`)
- [x] 6. Hierarchical child-to-parent taxonomy sharing without double-counting (`HierarchicalFeatureLearner`)
- [x] 7. Continuous-time long-term & recent preference profiles (`TemporalPreferenceModel`, inactivity-safe decay & historical snapshots)
- [x] 8. Conditional feature interaction learning with lift & contrastive differentiation (`ConditionalAndContrastiveLearner`)
- [x] 9. Character-specific & scene-aligned preference intelligence (strictly grounded, spoiler-safe, no blind trait/anime projection)
- [x] 10. Contradiction handling, cold-start library/legacy compatibility & playback language/quality modelling
- [x] 11. Explainable evidence-backed taste summaries & reversible user correction/agency contracts
- [x] 12. Versioned SQLDelight TasteFusion storage & non-destructive migration (`143.sqm`, `ytie_tastefusion.sq`, `TasteFusionRepositoryImpl`, coupled deletions)
- [x] 13. BehaviourSense incremental optimization (bulk state/count/content-timestamp queries cutting no-op/incremental latency ~10x) & `TasteFusionPipeline` / `TasteFusionWorker`
- [x] 14. Stable Phase 1E TasteRank consumption contract (`TasteRankConsumer`, `TasteFusionRankAdapter`)
- [x] 15. Evaluation framework & model feasibility analysis (`TasteFusionEvaluator`; deterministic adaptive fusion retained with 0 genuine confirmed labels)
- [x] 16. Domain scenario tests, migration 143, incremental/rebuild equivalence, deletion/reset safety & 200-anime benchmarks (`TasteFusionDomainTest`, `TasteFusionIntegrationAndBenchmarkTest`)
- [x] 17. Signed ARM64 debug APK build & verification (`app/build/outputs/apk/debug/`)

## Phase 1E — TasteRank

- [x] 1. Baseline & infrastructure audit (`LocalAnimeRecommendationEngine`, `HomeScreenModel`, `DiscoveryScreenModel`, `TasteFusionProfile`, `TasteRankConsumer`, `ContentSenseRepository`, `FeedbackRepository`)
- [x] 2. Persistent handoff & authoritative architecture docs (`docs/ytie/tasterank/{ARCHITECTURE,HANDOFF,DECISIONS}.md`)
- [x] 3. Core TasteRank domain contracts & normalized candidate content representation (`tachiyomi.domain.tasterank.model.*`, `CandidateContentNormalizer`)
- [x] 4. Hierarchical taxonomy deduplication & correlated-tag saturation (`HierarchicalTaxonomyDeduplicator`)
- [x] 5. Multi-channel candidate retrieval with bounded pools & canonical season/OVA/remake preservation (`MultiChannelCandidateRetriever`)
- [x] 6. Confidence-aware statistical scoring, language intelligence, negative/explicit gates & conditional refinement (`TasteRankStatisticalScorer`, `ConditionalPreferenceRefiner`)
- [x] 7. Deterministic MMR relevance-diversity re-ranking & spoiler-safe evidence-backed explainability (`TasteRankReranker`, `TasteRankExplainer`, `TasteRankEngine`)
- [x] 8. Versioned 64-feature ML schema, artifact validation, linear/MLP rankers & chronological trainer (`tachiyomi.domain.tasterank.ml.*`)
- [x] 9. Reproducible baseline & ablation evaluation suite (`TasteRankEvaluator`, `TasteRankDomainTest`)
- [x] 10. Production coordinator, recommendation cache, engine-mode rollback & YTIE attribution (`TasteRankCoordinator`, `TasteRankRecommendationCache`, `RecommendationPreferences`, `YtieEvent`, `YtieBehaviouralEngine`, `AppModule`)
- [x] 11. Home & Explore (`DiscoveryScreenModel`) integration + coupled deletion/reset invalidation (`YtieEventRepositoryImpl`, `HomeScreenModel`, `DiscoveryScreenModel`)
- [x] 12. Integration, regression & large-catalogue benchmarks (1k, 5k, 10k, 25k) (`TasteRankIntegrationAndBenchmarkTest`)
- [x] 13. Signed ARM64 debug APK build & final verification (`app/build/outputs/apk/debug/`)

## Phase 1F — Intelligence Evaluation & Calibration

- [x] 1. End-to-end production pipeline wiring audit & fixes (playback/feedback/deletion worker triggers, `HomeScreenModel` & `DiscoveryScreenModel` profile observation, `TasteRankCoordinator` cache key & stale-profile guard, monotonic `profileRevision` on `forceRebuild`, cross-anime cleanup on deletion)
- [x] 2. Continuous exposure-based evaluation infrastructure (`RecommendationQualityEvaluator`, `RecommendationQualityReporter`, `DiscoveryComponents` impression attribution, `isPersonalized` cohort join, `AppModule` DI)
- [x] 3. Recommendation quality comparison & 10-component ablation suite (`TasteRankEvaluator`, `TasteRankDomainTest` 6-scenario comparison)
- [x] 4. Scoring calibration & explanation grounding audit (`TasteRankStatisticalScorer` confidence fix, `TasteRankExplainer` dislike/unknown/character/library-root grounding fixes)
- [x] 5. ML readiness & ContentSense coverage audit (64-feature schema, linear/MLP contracts, 0 genuine labels -> learned ranking deferred; 0% remote story-arc/scene coverage documented, unresolved observations preserved)
- [x] 6. Repeated warmup/p95 benchmarks, full regression suites (Domain 263/263, App YTIE/Home/Discovery 186/186), signed ARM64 debug APK (`065f6944e557a274d2a186ae650efdfcff35f438e14ce39f42e684baa7d3659c`), and `docs/ytie/tasterank/PHASE_1F_REPORT.md`

### Relevant Files
- `domain/src/main/java/tachiyomi/domain/tasterank/...` (Phase 1E core domain & ML contracts)
- `app/src/main/java/eu/kanade/tachiyomi/data/tasterank/...` (Coordinator, cache, DI)
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/{HomeScreenModel,LocalAnimeRecommendationEngine}.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt`
- `app/src/main/java/eu/kanade/domain/recommendation/service/RecommendationPreferences.kt`

## Phase 2 — Personalization Settings & Watch History

- [x] 1. You-menu navigation fix: distinct Personalization settings and Watch history destinations, redundant Taste profile row removed (`MoreScreen.kt`)
- [x] 2. Explicit preferences over existing playback, language, recommendation and TasteFusion APIs with no second preference store (`PersonalizationSettingsScreen.kt`)
- [x] 3. Real discovery control: `diversityLambda` threaded through `TasteRankCoordinator`/`TasteRankRequest`/cache key; unsupported novelty/recency sliders omitted and documented
- [x] 4. Inferred Taste Profile across all eight taxonomy dimensions with affinity/confidence separation, evidence inspection, conditional and character preferences, evolution snapshots and empty states
- [x] 5. Reversible corrections (confirm/reject, like/dislike, correct, clear) and individual/all resets that refresh TasteFusion and TasteRank without deleting watch history
- [x] 6. Engine mode/active-engine/label-availability controls, behavioural recording switch, export and delete in one place
- [x] 7. Paged playback-session query layer and per-session deletion with timeline/aggregate rebuild and cache/BehaviourSense invalidation (`ytie_behavioural.sq`, `YtieEventRepositoryImpl`, `YtieBehaviouralEngine`)
- [x] 8. Watch History rewrite: canonical anime grouping, episode/session expansion, compact interval timelines, active vs media time, coverage, unobserved gaps, resume/rewatch, legacy marking and overlap de-duplication
- [x] 9. History search, newest/oldest sort, date-range presets, completion filters and preserved expansion state
- [x] 10. History management/privacy: per-record, per-anime and clear-all deletion with confirmations plus JSON export, separate from library/progress deletion
- [x] 11. Tests: `WatchHistoryGroupingTest` (10) plus engine per-session-deletion integration in `YtieEngineAndStorageTest`
- [x] 12. Signed ARM64 debug APK (`acc95c6b78506e32730f12b62a9276e2b9a19eacd2257eb12270fb5a78966399`) and `PHASE_2_REPORT.md`

### Relevant Files
- `app/src/main/java/eu/kanade/presentation/more/{MoreScreen,PersonalizationSettingsScreen,WatchHistoryScreen}.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt`
- `data/src/main/java/tachiyomi/data/ytie/YtieEventRepositoryImpl.kt`
- `data/src/main/sqldelightanime/dataanime/ytie_behavioural.sq`
- `app/src/main/java/eu/kanade/domain/recommendation/service/RecommendationPreferences.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/tasterank/{TasteRankCoordinator,TasteRankRecommendationCache}.kt`
