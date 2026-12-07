# TasteRank (Phase 1E) — Continuation Handoff

## Current Status
- **Git HEAD**: `ca450e48a` (committing Stage A checkpoint next)
- **Current Milestone**: Stage A Complete -> Starting Stage B Milestone 10 (`TasteRankCoordinator`, `TasteRankRecommendationCache`, `RecommendationPreferences`, `YtieEvent` attribution, DI).
- **Compiles**: Yes (`:domain:testDebugUnitTest --tests "tachiyomi.domain.tasterank.*"` passed 19/19).

## Completed Work
- Stage A (Milestones 1–9) implemented and verified in `domain/src/main/java/tachiyomi/domain/tasterank/`:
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
  - `domain/src/test/java/tachiyomi/domain/tasterank/TasteRankDomainTest.kt` (19 tests PASS).

## Relevant Files & Symbols
- Domain entry: `TasteRankEngine.rank(...)`, `CandidateContentNormalizer`, `TasteRankEvaluator`
- Next Stage B targets:
  - `app/src/main/java/eu/kanade/domain/recommendation/service/RecommendationPreferences.kt`
  - `domain/src/main/java/tachiyomi/domain/ytie/model/YtieEvent.kt`
  - `app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt`
  - `app/src/main/java/eu/kanade/tachiyomi/data/tasterank/TasteRankRecommendationCache.kt`
  - `app/src/main/java/eu/kanade/tachiyomi/data/tasterank/TasteRankCoordinator.kt`
  - `app/src/main/java/eu/kanade/domain/DomainModule.kt` & `app/src/main/java/eu/kanade/tachiyomi/di/AppModule.kt`
  - `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreenModel.kt`
  - `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt`

## Exact Next Unfinished Task
- Implement Stage B Milestone 10:
  1. Add `tasteRankEngineMode()`, `unknownLanguagePolicy()` preferences to `RecommendationPreferences.kt`.
  2. Extend `YtieEventPayload.Recommendation` & `YtieBehaviouralEngine` with optional `algorithmVersion`, `profileRevision`, `recommendationContext`, `candidateId`.
  3. Create `TasteRankRecommendationCache` & `TasteRankCoordinator` (including `LocalAnimeRecommendationEngine` fallback, shadow evaluation, cache invalidation hooks, and `HomeMediaItem` mapping).

## Commands Needed to Continue
- `./gradlew :domain:testDebugUnitTest --tests "tachiyomi.domain.tasterank.*" --quiet`
- `./gradlew :app:testDebugUnitTest --tests "eu.kanade.tachiyomi.data.tasterank.*" --quiet`
- `./gradlew :app:testDebugUnitTest --tests "eu.kanade.tachiyomi.ui.home.*" --tests "eu.kanade.tachiyomi.ui.discovery.*" --quiet`

## Executed Tests & Results
- `:domain:testDebugUnitTest --tests "tachiyomi.domain.tasterank.*"` -> PASS (19/19 tests).
- `:app:testDebugUnitTest --tests "eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngineTest"` -> PASS.

## Known Failures / Unresolved Issues
- None.
