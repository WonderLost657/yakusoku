# TasteRank (Phase 1E / 1F) — Continuation Handoff

## Current Status
- **Git HEAD**: `b74740e74` (Phase 1F evaluation, calibration, and pipeline wiring on top of Phase 1E `ee7692afd` & Explore fix `e294c27dc`).
- **Current Milestone**: Phase 1F complete. Full YTIE pipeline verified; signed ARM64 debug APK produced; `PHASE_1F_REPORT.md` generated.
- **Active engine**: `TasteRankEngineMode.TASTERANK_STATISTICAL` (0 genuine BehaviourSense labels → learned/ML ranking remains deferred/disabled by design).
- **Compiles/tests**: Yes. `:domain:testDebugUnitTest` `263/263` pass; `:app:testDebugUnitTest` YTIE + Home + Discovery suites `186/186` pass.

## Phase 1F Additions
- `domain/src/main/java/tachiyomi/domain/tasterank/service/RecommendationQualityEvaluator.kt` & `RecommendationQualityEvaluatorTest.kt` (9 tests).
- `app/src/main/java/eu/kanade/tachiyomi/data/tasterank/RecommendationQualityReporter.kt` (registered in `AppModule`).
- Pipeline/wiring fixes in `YtieBehaviouralEngine`, `YtieEventRepositoryImpl`, `BehaviourSensePipeline`, `TasteFusionPipeline`, `ContentEnrichmentWorker`, `BehaviourSenseWorker`, `TasteFusionWorker`, `TasteRankCoordinator`, `HomeScreenModel`, `DiscoveryScreenModel`, `AppModule`.
- Calibration & explanation fixes in `TasteRankStatisticalScorer`, `TasteRankExplainer`, `TasteRankEngine`, `TasteRankEvaluator`.
- Report: `docs/ytie/tasterank/PHASE_1F_REPORT.md`.

## Verified APK (Phase 1F)
- `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (98,950,347 bytes)
- SHA-256: `065f6944e557a274d2a186ae650efdfcff35f438e14ce39f42e684baa7d3659c`
- Signed: `CN=Android Debug` (SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`)

## Next Phase
- Stop after Phase 1F. Personalization Settings and Watch History will be addressed separately.

## Completed Work
### Stage A (committed, `e83ef3bbf`)
- `domain/src/main/java/tachiyomi/domain/tasterank/`:
  - `model/TasteRankModels.kt`
  - `service/CandidateContentNormalizer.kt`
  - `service/HierarchicalTaxonomyDeduplicator.kt`
  - `service/MultiChannelCandidateRetriever.kt`
  - `service/ConditionalPreferenceRefiner.kt`
  - `service/TasteRankStatisticalScorer.kt`
  - `service/TasteRankReranker.kt`
  - `service/TasteRankExplainer.kt`
  - `service/TasteRankEngine.kt`
  - `service/TasteRankEvaluator.kt`
  - `ml/TasteRankMlContracts.kt`
  - `domain/src/test/java/tachiyomi/domain/tasterank/TasteRankDomainTest.kt` (19 tests).

### Stage B (committed)
- New: `app/src/main/java/eu/kanade/tachiyomi/data/tasterank/TasteRankCoordinator.kt` (643 lines) — orchestration across engine modes, legacy fallback, shadow evaluation, ML-artifact guardrails, cache invalidation hooks, `HomeMediaItem` mapping.
- New: `app/src/main/java/eu/kanade/tachiyomi/data/tasterank/TasteRankRecommendationCache.kt` — bounded cache keyed by context/profile/catalog/explicit+effective profile/dismissed/feedback clock/engine+language prefs.
- New: `app/src/test/java/eu/kanade/tachiyomi/data/tasterank/TasteRankIntegrationAndBenchmarkTest.kt` (2 tests: end-to-end + catalog benchmarks).
- Modified:
  - `app/src/main/java/eu/kanade/domain/recommendation/service/RecommendationPreferences.kt` — `tasteRankEngineMode()`, language-mode/unknown-language prefs.
  - `domain/src/main/java/tachiyomi/domain/ytie/model/YtieEvent.kt` — recommendation payload gains `algorithmVersion`, `profileRevision`, `recommendationContext`, `candidateId`.
  - `app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt` — attribution recording overloads.
  - `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreenModel.kt` — routes through coordinator, preserves `HomeMediaItem` contract.
  - `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt` — Explore integration + request-key/attribution gating.
  - `app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt` — cache/invalidation hook.
  - `app/src/main/java/eu/kanade/domain/DomainModule.kt`, `app/src/main/java/eu/kanade/tachiyomi/di/AppModule.kt` — DI.

## Verified Results
- `:domain:testDebugUnitTest` — 243 tests, 0 failures, 0 errors.
- `:app:testDebugUnitTest` — 162 tests, 0 failures, 0 errors.
- `./gradlew :app:assembleDebug` — **EXIT=0**. APKs rebuilt at 18:55.
  - `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (98,901,195 bytes)
  - SHA-256 `f6773b78e09a3a20fb7a4c11ca698c5ccdb3f5a86954a907547e84021ea96223`
  - Signed: Android Debug cert `CN=Android Debug` (SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`)
- Benchmarks (`TASTERANK_BENCHMARK`, synthetic catalogue, debug build):
  - 1k: feature build 291.54 ms, rank e2e 63.26 ms, ML 600 10.59 ms, cold coord 493.30 ms, cached 7.73 ms
  - 5k: 628.67 ms / 96.76 ms / 6.10 ms
  - 10k: 869.02 ms / 60.36 ms / 5.82 ms
  - 25k: 1883.37 ms / 160.11 ms / 1.57 ms

## Exact Next Unfinished Task
1. Produce the final Phase 1E report (capabilities, activation, data availability, benchmarks, limitations, APK path).
2. Optional hardening for Phase 1F: gather genuine labels to cross the 120/500 ML activation gates.

## Commands Needed to Continue
- `./gradlew :domain:testDebugUnitTest --tests "tachiyomi.domain.*" --quiet`
- `./gradlew :app:testDebugUnitTest --tests "eu.kanade.tachiyomi.data.tasterank.*" --quiet`
- `./gradlew :app:testDebugUnitTest --tests "eu.kanade.tachiyomi.ui.home.*" --tests "eu.kanade.tachiyomi.ui.discovery.*" --quiet`
- `./gradlew :app:assembleDebug --quiet`

## Known Failures / Unresolved Issues
- None in tests. Prior `HomeScreenModelRuntimeIntegrationTest` recovery failure fixed via `effectiveProfileHash` in `TasteRankCacheKey`.
- Learned ranker remains disabled: 0 genuine labels (< 120 linear / < 500 MLP gate).

## Environment Caveat
- Prior agent hit Antigravity quota; continuing on OpenCode free model. Rely on this file + `DECISIONS.md` + `ARCHITECTURE.md`, not volatile context.

## Phase 2 Update (Personalization Settings & Watch History)

- `diversityLambda` is now a real preference (`RecommendationPreferences.diversityLambda()`,
  default 0.78, clamped 0.55–0.95) threaded through `TasteRankCoordinator` into
  `TasteRankRequest` and `TasteRankCacheKey`.
- `PersonalizationSettingsScreen` replaces the old taste-profile screen and presents the
  existing TasteFusion profile (explicit preferences separate from inferred taste,
  evidence inspection, conditional/character preferences, evolution, corrections).
- `WatchHistoryScreen` now reads YTIE playback sessions (paged) plus compatible legacy
  history, grouped by canonical anime → episode → session, with search/filters/date
  ranges, interval timelines, session details and per-record/per-anime/clear-all
  deletion plus export.
- Commits: `cb5b837b6`, `da6021442`, `9b993d0a4`, `f883de157` (plus the docs commit).
- Tests: `WatchHistoryGroupingTest` 10/10; `YtieEngineAndStorageTest` 15/15 including
  per-session deletion. Full app suite: 1080 tests, 1 pre-existing unrelated failure
  (`AnilistPlaybackTrackingTest` MockK `activeTracker()` stub), 2 skipped.
- APK: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`,
  SHA-256 `acc95c6b78506e32730f12b62a9276e2b9a19eacd2257eb12270fb5a78966399`.
- Visual verification is pending: no emulator or device was attached.

## Exact Next Unfinished Task (Phase 2)
1. Render the new screens on an emulator/device and capture the required screenshots.
2. Collect genuine confirmed labels to cross the learned-ranking gates (120 linear / 500 MLP).
