# Release checklist

## H1 — Reliability
- [x] M5 code changes verified against `:domain` (551/551), `:source-api` (57/57), `backend` (123 passed / 17 skipped), and `:app` unit/Compose/SQLite suites (1,197 executed: 1,194 passed, 2 live-Firebase skipped, 1 `-Xmx512m` GC cold spike `#0083` which passed 4/4 in isolation)
- [ ] Physical-device startup ANR checks `#0052/#0056` and upgrade install over prior build

## H2 — Integration
- [x] Anime & manga Adaptive Source Selection coexistence and evidence separation verified (`AdaptiveSourceSelectionTest` 8/8, `MangaAdaptiveSourceSelectionTest` 8/8)
- [x] Unified YTIE reading pipeline, cross-media toggle, cache invalidation, and 24h attribution verified (`UnifiedReadingTest` 8/8, `UnifiedReadingIntegrationTest` 2/2)
- [x] SQLite migrations verified: anime/YTIE `139 -> 148` and manga `24 -> 33` (`check_upgrades.py`, `YtieEngineAndStorageTest`)

## H3 — Visual
- [x] `MangaSourcePicker` sheet scrolling footer fix and Cinematic Noir consistency review across Anime, Manga, and Shared screens
- [ ] On-device visual, TalkBack, font scaling, reduced motion, and `ReaderActivity`/`PlayerActivity` surface checks

## H4 — Security and performance
- [x] Extension API `1.4/1.5`, signer/per-build trust, repo approval, and profile/sync/notification route isolation (`MangaExtensionTest` 8/8, `MangaProfileAndSyncIsolationTest` 2/2)
- [x] `SCENARIO 09` `< 50 ms` warm assertion passes (`0.04s`) and isolated `RecommendationCatalogScaleTest` passes (4/4)
- [ ] Full-suite heap sensitivity (`#0083`) and R8/D8 metadata warning (`#0084`) resolved or waived

## H5 — Release
- [x] Fresh signed ARM64 debug APK built from `54e47830e` and verified (`yakusoku-0.18.2.1-8406-m5-arm64-v8a-debug.apk`, SHA-256 `b9ac4164...3028e8`)
- [x] Consolidated physical-device acceptance workflow written (`PHYSICAL_DEVICE_ACCEPTANCE.md` Sections A–K)
- [ ] Authorized production backend deployment, `#0027` two-device replay, and production signing

- [x] [V6 local sync verification](../../project-velocity/STAGE_V6_REPORT.md) and V5 APK reconciliation.
- [ ] Complete physical local acceptance, then obtain separate deployment authorization. Verify hosted pool budget, old-client replay, deletion and two-device restore per the V6 runbook gate.

## Velocity V7

- [ ] Resolve [V7 gates](../../project-velocity/STAGE_V7_HANDOFF.md) before distribution. A signed debug build does not certify minified execution or 16 KiB support.

## Velocity V8 gates

- [ ] Verify [signed candidate and physical upgrade](../../project-velocity/STAGE_V8_HANDOFF.md), startup traces, navigation, privacy and media stress.
- [ ] Resolve [compatibility and infrastructure gates](../../project-velocity/V8_ROOT_CAUSE_REGISTER.md). Require actual shrunk execution, 4 and 16 KiB native results, selector and accessibility evidence.
- [ ] Retain genuine quality, provenance, two-device and authorized production checks separately.
