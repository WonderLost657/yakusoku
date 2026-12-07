# Phase 1F — Intelligence Evaluation & Calibration Report

## 1. End-to-End Integration Results
All six YTIE stages (`Behavioural Event Engine → ContentSense → BehaviourSense → TasteFusion → TasteRank → Evaluation`) are wired and verified end to end across production repositories, workers, pipelines, `TasteRankCoordinator`, `HomeScreenModel`, `DiscoveryScreenModel`, and `RecommendationQualityReporter`:
- Search / Details / Playback / Rewatch → `YtieBehaviouralEngine` → `BehaviourSensePipeline` → `TasteFusionPipeline` → `TasteRankCoordinator` → updated Home & Explore recommendations.
- Technical playback failures (`TechnicalErrorCategory`) trigger confounder detection without generating unjustified negative preferences.
- Explicit dislikes (`FeedbackRepository` / `DISLIKE` / low rating) and hard exclusions suppress candidates across `TASTERANK_STATISTICAL`, `ORIGINAL_LEGACY`, `SHADOW_EVALUATION`, and fallback paths.
- User preference corrections (`rejectInferredFeature`) increment `profileRevision` monotonically and invalidate recommendation cache.
- Newly arriving ContentSense metadata triggers BehaviourSense reprocessing and TasteFusion profile updates.
- Selective (`deleteAnimeData`) and full (`clearAllData`) deletions purge dependent behavioural, attachment, BehaviourSense, and TasteFusion state and invalidate caches & in-memory ML artifacts.

## 2. Verified Defects & Fixes
1. **Explore Impression Attribution Missing** (`e294c27dc`): `ExploreEditorialFeed` did not emit `RECOMMENDATION_IMPRESSION` events, making Explore selection rate unmeasurable. Added `onItemDisplayed` with real item index resolution guarded to `DiscoveryCategory.RECOMMENDED`.
2. **Same-Session Pipeline & UI Stale State** (`b74740e74`): Workers were only enqueued on `App.onStart` with 15s/25s/35s delays, chained workers kept long delays, and `HomeScreenModel`/`DiscoveryScreenModel` did not subscribe to `TasteFusionRepository.subscribeProfile()`. Wired `onPlaybackEnded`, `onFeedbackToggled`, and `onAnimeDataDeleted` to enqueue immediate/chained worker updates, and subscribed both screen models to profile revision updates.
3. **Cache Key & Stale Profile After Deletion / Episode Completion** (`b74740e74`):
   - `TasteRankCoordinator` `effectiveProfileHash` omitted library `seenCount`/`totalCount` progress and latest history timestamp, risking stale hits after completing a library anime. Added full library progress & history timestamp hashing, full catalog fingerprinting, and `processingState != null` verification before trusting a stored `TasteFusionProfile`.
   - `YtieEventRepositoryImpl.deleteBehaviouralDataForAnime` now clears stale cross-anime evidence (`deleteCrossAnimeEvidence`), and `clearAllData` clears any in-memory `optionalModelArtifact`.
4. **Monotonic `profileRevision` Reset on `forceRebuild`** (`b74740e74`): `TasteFusionPipeline.runIncrementalUpdate(forceRebuild = true)` (used by `updateExplicitAndRebuild`) discarded `prevProfile`, resetting `profileRevision` back to `1`. Fixed to preserve `prevProfile` so revisions increment monotonically.
5. **Continuous Evaluation `isPersonalized` Gap** (`b74740e74`): `RECOMMENDATION_IMPRESSION` events omitted `isPersonalized`, collapsing personalized vs non-personalized lift cohorts. Passed `isPersonalized` from `HomeScreenModel`/`DiscoveryScreenModel` and added `RECOMMENDATION_LIST_GENERATED` join fallback in `RecommendationQualityReporter` (now registered in `AppModule`).
6. **BehaviourSense Explicit Feedback Sync** (`b74740e74`): `BehaviourSensePipeline` now reflects `Reaction.NEUTRAL` or updated reactions from `FeedbackRepository` and includes `feedbackClock` in its incremental signature.

## 3. Recommendation Evaluation Results (Synthetic Offline Suite)
`RecommendationQualityEvaluator` + `RecommendationQualityReporter` provide exposure-based continuous evaluation (position buckets `1`, `2-3`, `4-10`, `11+`, attribution windows, MRR/NDCG@K over displayed order, cohort sample thresholds `minCellSamples = 30`, chronological bucketing, unobserved != negative).

Synthetic offline comparison (`TasteRankDomainTest` 6-scenario suite, `k = 2` — **synthetic only, not real-world empirical proof**):

| Method | P@2 | R@2 | NDCG@2 | MRR | PairAcc | Div | Nov | Rep | Explicit | Stab | Grounding |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `popularity_baseline` | 0.250 | 0.417 | 0.374 | 0.417 | 0.167 | 0.598 | 0.000 | 0.083 | 0.833 | 1.000 | 1.000 |
| `legacy_local_recommendation_engine` | 0.250 | 0.417 | 0.313 | 0.333 | 0.000 | 0.598 | 0.000 | 0.083 | 0.833 | 1.000 | 1.000 |
| `basic_genre_similarity` | 0.583 | 0.917 | 0.874 | 0.917 | 1.000 | 0.554 | 0.000 | 0.083 | 0.833 | 1.000 | 1.000 |
| `contentsense_similarity_only` | 0.583 | 0.917 | 0.813 | 0.833 | 1.000 | 0.554 | 0.000 | 0.083 | 0.833 | 1.000 | 1.000 |
| `tastefusion_raw_adapter_only` | 0.583 | 0.917 | 0.874 | 0.917 | 1.000 | 0.554 | 0.000 | 0.083 | 0.833 | 1.000 | 1.000 |
| `tasterank_statistical_full` | 0.667 | 1.000 | 1.000 | 1.000 | 1.000 | 0.481 | 0.472 | 0.000 | 1.000 | 1.000 | 1.000 |

## 4. Ablation Findings & Calibration Changes
- Expanded `TasteRankEvaluator` to cover all 10 component ablations (`long_term`, `recent_interest`, `character`, `narrative`, `conditional`, `negative_penalties`, `hierarchical_dedup`, `confidence_weighting`, `quality_priors`, `mmr_diversity`) plus evidence-backed explanation grounding verification.
- On the 6-scenario suite, ablating `recent_interest` reduced NDCG@2 (`1.000 → 0.938`) and MRR (`1.000 → 0.917`).
- **Scoring calibration fix** (`TasteRankStatisticalScorer`): fixed `overallConfidence` double-penalizing `knownPreferenceCoverage` (`avgProfileConf` now divides `confSum / knownFeatureMass` instead of `totalFeatureMass`, so partial-overlap high-confidence matches stay calibrated).
- **Explanation audit fixes** (`TasteRankExplainer`, `TasteRankEngine`):
  - Filtered `"Disliked: ..."` notes so disliked features never trigger `"Matches your explicit preference..."`; grounded explicit preference summaries directly from `"Preferred: ..."` names rather than unrelated inferred tags.
  - Restricted `libraryFranchiseRoots` to actual library/completed/favorite entries so non-library entries never claim `"in your library"`.
  - Softened 2-anime conditional phrasing and character phrasing (`"Aligned with characters or traits you liked."`), and avoided `"Balanced pick across your taste profile."` when `overallConfidence < 0.15f` and overlap is empty.

## 5. Metadata Coverage & Genuine Data Availability
- **ContentSense coverage**: Anime-level structured metadata & deterministic synopsis/genre extraction are active; character metadata is populated where AniList details resolve; remote-stream **story-arc and scene-level coverage remain 0%** by default unless authorized annotations/subtitles are ingested. `UnresolvedContentObservation` records are preserved for non-duplicating backfill.
- **Genuine labels**: **0** confirmed BehaviourSense labels in the cold repository.

## 6. ML Readiness & Deployment Decision
- Verified contracts: 64-feature `TasteRankFeatureSchemaV1`, 65-param `LinearRankerModel`, 2,113-param `CompactMlpRankerModel`, SHA-256 checksum & schema-hash validation, deterministic inference, corrupt/tampered artifact rejection, chronological split without future leakage, statistical fallback, and deletion invalidation.
- **Deployment decision**: **DEFERRED**. Genuine labels (`0`) are below minimum gates (`120` linear / `500` MLP); `TASTERANK_STATISTICAL` remains the active production engine, and `TASTERANK_LEARNED` remains safely gated.

## 7. Performance Results (Debug Robolectric JVM, Warmup + 7 Runs)
| Catalogue | Feature Build | Rank Median | Rank p95 | ML 600 Median | Coord Cold (1k) | Coord Warm (1k) |
|---:|---:|---:|---:|---:|---:|---:|
| 1,000 | 219.00 ms | 35.01 ms | 42.86 ms | 1.62 ms | 220.04 ms | 6.31 ms |
| 5,000 | 508.99 ms | 35.63 ms | 55.84 ms | 2.25 ms | — | — |
| 10,000 | 787.67 ms | 57.36 ms | 86.37 ms | 1.89 ms | — | — |
| 25,000 | 1719.86 ms | 58.51 ms | 78.53 ms | 1.55 ms | — | — |

## 8. Remaining Limitations
- No genuine personal user viewing/feedback dataset exists in this environment, so empirical real-world quality and personalization lift remain unmeasured until accumulated during real usage.
- Debug Robolectric JVM timings measure relative algorithmic complexity, not physical Android device latency.
- Scene/story-arc coverage is 0% on default remote streams; fine-grained scene/arc inference depends on future authorized metadata sources.

## 9. Verification, Commits & APK
- `:domain:testDebugUnitTest`: **263/263 pass** (`failures=0, errors=0, skipped=0`).
- `:app:testDebugUnitTest` (all 19 YTIE/ContentSense/BehaviourSense/TasteFusion/TasteRank/Home/Discovery suites): **186/186 pass** (`failures=0, errors=0`).
  - *(Note: an earlier full `:app:testDebugUnitTest` sweep of 1,069 tests showed 1 unrelated pre-existing failure in `AnilistPlaybackTrackingTest > TrackEpisode await dispatches updateProgressFromPlayback for AniList` due to an unstubbed `TrackerManager.activeTracker()` mock.)*
- Commits: `e294c27dc`, `b74740e74` (+ Phase 1F documentation checkpoint).
- Signed ARM64 debug APK: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (98,950,347 bytes)
  - SHA-256: `065f6944e557a274d2a186ae650efdfcff35f438e14ce39f42e684baa7d3659c`
  - Signer: `CN=Android Debug` (SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`)
