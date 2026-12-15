# Stage M5 Final Integration Report

Baseline commit: `8be29e79b`  
Production/test closure commit: `54e47830e` (commit count `8406`)  
Release candidate artifact: `app/build/outputs/manga-m5/yakusoku-0.18.2.1-8406-m5-arm64-v8a-debug.apk`

## Checkpoints Delivered

- **M5A (`1623ff5a4`)**: Shared `AdaptiveSourceRanker`, `ReadingStore.successfulSourceUsageStats()`, `MangaAdaptiveSourceSelector`, `CanonicalMangaMatcher`, non-destructive `MangaScreenModel` async source switching, `MangaSourcePicker`, `MangaMatches` selection routing (`fromSource = false`), and `PersonalizationSettingsScreen` toggle.
- **M5B (`0bb3c6537`)**: Audited full `Behavioural Event Engine -> ContentSense -> BehaviourSense -> TasteFusion -> TasteRank -> Continuous Evaluation` pipeline across anime and manga; guarded `RecommendationQualityEvaluator.readingQuality` against exposure-less orphan cohorts; verified `MangaMatches` cross-media transfer, disabling transfer (`TasteRankRecommendationCache.transferChanges`), direct manga evidence, evidence deletion, and `StatsTab` 24-hour attribution via `UnifiedReadingIntegrationTest`.
- **M5C (`05b795513`)**: Extended `docs/design/cinematic-noir-evolution/check_upgrades.py` to cover anime/YTIE `139 -> 148` (`ytie_reading`, `ytie_local_choice`) and manga `24 -> 33`; updated `YtieEngineAndStorageTest` schema 148 & reopen verification; added `EXTRA_PROFILE_SLOT` checks in `NotificationReceiver`, `ReaderActivity`, `PlayerActivity`, and `MainActivity`; added `MangaProfileAndSyncIsolationTest` verifying overlapping numeric IDs across profile DBs, `MangaCoverCache`, `ChapterCache`, `MangaSourcePreferenceScope`, notification routes, and outbound `accountsync` exclusion of all manga/reading/cross-media data.
- **M5D (`8b7840e91`, `54e47830e`)**: Isolated `Injekt` and main dispatcher state in `MangaPersonalStageM4Test`, `AdaptiveSourceSelectionTest`, and `YakusokuOnboardingGateTest`; replaced `UnconfinedTestDispatcher` + `runBlocking` race in `MangaPersonalStageM4Test` with `Dispatchers.Unconfined`; replaced relaxed `UiPreferences` mock in `YakusokuOnboardingGateTest`; added JIT warmup to `RecommendationQualityEvaluationTest SCENARIO 09` preserving `< 50ms`; documented `#0052/#0056`, `#0083`, and `#0084`.
- **M5E (`f6a45b17d`)**: Added `.weight(1f, fill = false)` to `MangaSourcePicker` scrollable list so footer actions stay visible on tall source lists; tightened `MangaRestorationTest` regex boundary so anime YTIE/playback isolation remains enforced alongside `MangaAdaptiveSourceSelector` and shared `SourceUsageStat`. `adb devices -l` confirmed no physical device or emulator attached; native acceptance gates remain retained.
- **M5F**: Fresh signed ARM64 debug APK built from `54e47830e`, verified with `aapt2`, `unzip -tq`, and `apksigner`; documentation and `PHYSICAL_DEVICE_ACCEPTANCE.md` (Sections A–K) consolidated.

## Verification Summary (Fresh Post-Edit Runs on `54e47830e` / Unchanged Upstream Modules)

- `:domain:testDebugUnitTest --rerun` (commit `0bb3c6537` pipeline baseline; unchanged in later UI/test commits): **551 tests**, 0 failed, 0 skipped across 53 XML suites (`UnifiedReadingTest` 8/8, `BehaviourSenseDomainTest` 10/10, `ContentSenseDomainTest` 8/8, `TasteFusionDomainTest` 15/15, `TasteRankDomainTest` 22/22, `RecommendationQualityEvaluatorTest` 9/9).
- `:source-api:testDebugUnitTest --rerun` (unchanged after `8b7840e91`): **57 tests**, 0 failed, 0 skipped (`AnilistMetadataTest` 33, `MatchingRegexRegressionTest` 1, `AniZipEpisodeServiceTest` 7, `KitsuEpisodeServiceTest` 16).
- `backend/.venv/bin/python -m pytest -q`: **123 passed, 17 skipped**, 0 failed (`50.18s`).
- `python3 docs/design/cinematic-noir-evolution/check_upgrades.py`: anime/YTIE `140..148 OK` (`126 schema objects` matching `HEAD`), manga `25..33 OK` (`26 schema objects` with documented upstream `26.sqm` `mangas_categories.last_modified_at` & trigger drift).
- Full `:app:testDebugUnitTest --rerun` on `54e47830e`: **1,197 tests across 147 files**: **1,194 passed**, **2 skipped** (`LiveAccountPersistenceTest` requiring live Firebase credentials), **1 failed** (`RecommendationCatalogScaleTest` N=500 cold run `1186.542 ms` vs `< 1000 ms` under `-Xmx512m` heap churn; warm median `109.974 ms`, warm P95 `166.072 ms`).
- Isolated `RecommendationCatalogScaleTest` on `54e47830e`: **4 passed, 0 failed, 0 skipped** (`N=500`: cold `43.412 ms`, warm median `55.883 ms`, warm P95 `72.894 ms`).
- APK packaging (`:app:assembleDebug` on `54e47830e`): succeeded in `4m25s`; 8,712 D8 frames logged for R8 `8.9.32` Kotlin 2.4.0 metadata warnings on `:i18n` (`#0084`, non-fatal toolchain issue).

## APK Source Commit vs Documentation HEAD

The APK (`yakusoku-0.18.2.1-8406-m5-arm64-v8a-debug.apk`) was compiled and signed from production/test commit `54e47830e`. Only Markdown documentation, `PHYSICAL_DEVICE_ACCEPTANCE.md`, and `.projectmem/` files were committed in the final documentation commit after `54e47830e`; zero Kotlin, SQL, Gradle, or resource changes exist after `54e47830e`.
