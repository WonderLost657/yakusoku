# Stage M5 release readiness

## Verified release candidate artifact

- Commit baseline: `8be29e79b` -> production/test closure commit `54e47830e` (commit count `8406`) -> final docs commit `HEAD` (zero code changes after `54e47830e`).
- File: `app/build/outputs/manga-m5/yakusoku-0.18.2.1-8406-m5-arm64-v8a-debug.apk` (`app/build/outputs/manga-m5/SHA256SUMS`)
- Package: `xyz.jmir.tachiyomi.mi.dev` (`versionCode = 132`, `versionName = 0.18.2.1-8406`, `targetSdkVersion = 36`)
- Architecture: `arm64-v8a` only (21 native libraries, 44,217,216 bytes uncompressed; `libmpv.so`, `libplayer.so`, `libimagedecoder.so`, `libffmpegkit.so`, `libarchive-jni.so`, `libquickjs.so`, `libsqlite3x.so`, `libconscrypt_jni.so`, `libc++_shared.so`, `libzstd-kmp.so`)
- Size: `100,281,203` bytes; SHA-256: `b9ac41642d2ddf74372fbcbd27736f44bae4626abcd61f316840f722cd3028e8`
- Integrity & signing: `unzip -tq` passed (`No errors detected`); `apksigner verify` passed under APK Signature Scheme v2 using debug certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee` (continuous with `stage-h` and `manga-m45` debug builds; debug-signed only, NOT production-distribution signed).

## Status matrix

| Gate / Workstream | Classification | Evidence & Notes |
| --- | --- | --- |
| M5 adaptive manga source selection (`AdaptiveSourceRanker`, `MangaAdaptiveSourceSelector`, `CanonicalMangaMatcher`, `MangaScreenModel`, `MangaSourcePicker`, `ReadingStore`) | Implementation complete | Verified on `54e47830e` (`AdaptiveSourceSelectionTest` 8/8, `MangaAdaptiveSourceSelectionTest` 8/8) |
| Host automated verification (`:domain`, `:source-api`, `backend`) | Complete (host suite) | `:domain` 551/551 passed (`--rerun`), `:source-api` 57/57 passed (`--rerun`), `backend` pytest 123 passed / 17 skipped (`50.18s`) |
| Host automated verification (`:app`) | Complete with 1 open timing benchmark & 2 live-Firebase skips | Full `:app:testDebugUnitTest --rerun` on `54e47830e`: 1,197 tests (1,194 passed, 2 skipped `LiveAccountPersistenceTest`, 1 failed `#0083` `RecommendationCatalogScaleTest` N=500 cold `1186.542 ms` under `-Xmx512m` heap churn); isolated `RecommendationCatalogScaleTest` passed 4/4 (`43.412 ms` cold / `55.883 ms` warm median) |
| Database migration integrity (Anime/YTIE `139 -> 148`, Manga `24 -> 33`) | Host SQLite & Robolectric verified; physical upgrade pending | `check_upgrades.py` verified `140..148` (126 objects) and `25..33` (26 objects, documented upstream `26.sqm` `mangas_categories` delta); `YtieEngineAndStorageTest` 16/16 passed; device upgrade acceptance retained |
| Native extension execution (Android DEX loading) | Pending hardware verification | Host Robolectric `MangaExtensionTest` 8/8 passed; `adb devices -l` returned 0 connected devices |
| Native reader rendering (`ReaderActivity` / `libimagedecoder.so`) | Pending hardware verification | Host `MangaReaderStageM3Test` 6/6 passed; on-device visual/gesture/rotation/process-death verification retained |
| Actual MPV playback (`PlayerActivity` / `libmpv.so`) | Pending hardware verification | Hardware surface/audio/PiP playback unverified on connected device |
| Anime recommendation integration | Host verified (`LocalAnimeRecommendationEngine` / `TasteRank`) | Pipeline & UI tests passed (`SCENARIO 09` warmed `0.04s`); `#0083` cold N=500 heap sensitivity retained |
| Manga recommendation integration | Host verified (`ReadingStore` / `MangaMatches` / `StatsTab`) | `UnifiedReadingTest` 8/8 and `UnifiedReadingIntegrationTest` 2/2 passed on host; visual device check pending |
| Real-world recommendation quality | Pending real-user evaluation | Statistical TasteRank remains active; synthetic profiles cannot prove real-world quality |
| Account repair physical-device acceptance (Patch 01) | Pending hardware verification | Host auth/profile/notification isolation tests passed (`AuthManagerTest` 23/23, `LocalProfileStoreTest` 4/4, `MangaProfileAndSyncIsolationTest` 2/2); `LiveAccountPersistenceTest` 2 skipped; hardware gate retained |
| Startup ANR resolution (`#0052`, `#0056`) | Retained (pending device trace) | Lazy DI (`MangaExtensionManager`, `ReadingStore` via `addSingletonFactory`) verified in code; main-thread YTIE/WorkManager trace still requires device verification |
| Physical-device upgrade acceptance | Pending hardware verification | Procedure consolidated in [PHYSICAL_DEVICE_ACCEPTANCE.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md) |
| Production deployment | Blocked / Unauthorized | No backend/Alembic/Firebase changes deployed; deferred to explicit authorization |
| Cross-device anime synchronization (`#0027`) | Pending authorized deploy & replay | Host `AccountSyncStoreTest` 4/4 & `YtieSessionSyncProjectionTest` 1/1 passed; real 2-device replay pending |
| Deferred feedback provenance (`#0032`) & deferred manga synchronization | Deferred by architecture | Feedback provenance deferred untouched; manga & reading state remain local-only (`MangaProfileAndSyncIsolationTest` passed across all `SyncCategory` outbound records) |

**Release verdict:** **NO-GO for unconditional production release** until physical-device acceptance (Sections A–J) clears and authorized backend deployment + Section K (`#0027`) succeed.
