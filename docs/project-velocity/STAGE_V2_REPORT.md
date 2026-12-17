# Velocity V2

Started on clean main at 15ba8e114. The numbered V2A–G checkpoints in the request split the V1 roadmap differently and put storage first.

## V2A · Manga database

Reproduced #0108 on both memo columns. Migration 33 stored UTF-8 JSON bytes when omitted. Fresh 34 stored text. SQLite preserved the same JSON but typeof and equality against a byte binding differed. The adapter expects bytes. Normal inserts bind encoded JsonObject, updates retain the current value on null. Empty JSON is {}, not zero bytes. Explicit SQL NULL violates NOT NULL.

SQLDelight rejected a direct hex literal in .sq. Fresh schema 35 and migration 34 use CAST to BLOB. Neither editing migration 33 nor changing fresh DDL alone would repair both deployed layouts. SQLite has no ALTER DEFAULT. The open helper transaction stages dependent rows before dropping the two parents, restores explicit identities and values without firing version updates and reinstates indexes and triggers. Staged text becomes bytes before triggers can fire. Existing BLOB values stay unchanged. No sqlite_master writes or FK disabling in the migration. Budget temporary space for the copies and journal. Test large libraries and interrupted upgrades on hardware before release.

SQLDelight expands wildcards using migration history. A first draft referenced a category timestamp absent from clean 34. The final migration joins a one-row default on the sole potentially shared column, preserving historical timestamps and supplying zero only on the older clean layout. It rebuilds that relation with the migration 26 trigger and canonicalizes the favorite trigger name. This removes all previous manga parity exceptions. Anime DDL is unchanged.

Run `python3 docs/design/cinematic-noir-evolution/check_upgrades.py` with Git history. Covers earliest available manga schema 24 through 35, clean 34 through 35, anime 139 through 148, row comparisons, integrity, foreign keys, view preparation, schema objects and defaults. The generated Android driver fixture and backup model round trip are separate checks. No user database was opened.

## V2B–F · Foundation

- B adbc94723 pinned Cargo and Gradle integration. C 953fcf933 registered the handshake and codec. D 8af45bfef added Kotlin orchestration. E ba7887d39 enabled the synthetic operation. F 66ae01cc4 added fixtures and measurements. A began at a138a1cb9 with follow-ups 33bec3f0d, 2824bc57d and f9b43847d. Use the complete checkpoint including the TEXT read repair.
- [Core](RUST_CORE_IMPLEMENTATION.md), [safety contract](JNI_SAFETY_CONTRACT.md), [toolchain](NATIVE_BUILD_AND_TOOLCHAIN.md) and [measurements](NATIVE_PARITY_AND_BENCHMARK_REPORT.md) describe the implementation. The 240-row host comparison favored Kotlin by 0.330 ms. No production use, UI changes or ranking migration.
- Initial SQLDelight task name was incorrect. Actual task is :data:generateDebugDatabaseInterface. Direct hex default failed generation. First focused run failed 1 of 17 on the missing category column. The next failed 1 of 17 on a trailing character from Framework getBlob for a legacy TEXT memo. Staged conversion fixed this without relaxing the byte assertions. Final focused 17/17 passed. Raw SQL and generated migration replay passed. Strict checker has no remaining manga exceptions.
- Strict Clippy first rejected constant chunks_exact loops. Typed array slices fixed #0110. Cargo fmt and strict Clippy passed. Four Rust tests passed in both debug and release. Host JVM -Xcheck:jni passed the three Velocity tests. Android instrumentation compiled but did not execute.

## V2G · Regression and packaging

At 66ae01cc4 the app selection passed 90 tests and domain passed 65 with zero failures, errors or skips. The 17 focused tests and three separate JVM tests overlap the app run. Debug/release Rust runs repeat the same four tests. No backend change or backend rerun. The final commit changes only packaging. Reproduce using the following from the repository root.

```sh
export VELOCITY_BENCH=1
./gradlew --offline --max-workers=2 --no-parallel --continue -PvelocityNative=true -PvelocityHost=true :app:testDebugUnitTest --tests '*Velocity*Test' --tests '*MangaRestorationTest' --tests '*MangaExtensionTest' --tests '*AccountRouteTest' --tests '*AccountSyncStoreTest' --tests '*LocalProfileStoreTest' --tests '*MangaProfileAndSyncIsolationTest' --tests '*YtieEngineAndStorageTest' --tests '*MangaCatalogueTest' --tests '*MangaExploreModelTest' --tests '*AdaptiveSourceSelectionTest' --tests '*MangaReaderStageM3Test' --tests '*MangaPersonalStageM4Test' --tests '*MediaSelectorTest' --tests '*UnifiedReadingIntegrationTest' --rerun :app:compileDebugAndroidTestKotlin :domain:testDebugUnitTest --tests '*VelocityBenchmarkTest' --tests '*UnifiedReadingTest' --tests '*DomainTest' --rerun
./gradlew --offline --max-workers=2 --no-parallel -PvelocityNative=true :app:assembleDebug
```

First opt-in build linked all ABIs but AGP assigned a different directory, leaving 21 libraries in the first archive. Rejected that build. c0bd7aabc passes AGP's actual directory to the strip step and checks the assembled archives. The final assembly succeeded in 92 s with warm caches. The next run reported all four native tasks and merge UP-TO-DATE. AGP reported it could not strip the already stripped file. Each packaged copy matched NDK llvm-strip output byte for byte. Two independent ARM64 output trees produced the same stripped SHA-256. The clean standalone link took 38.13 s. No clean full-app build time comparison is claimed.

### Verified ARM64 debug artifact

- Source `c0bd7aabc57c2ab7e9617b3dc4176508efd87b48`. Local copy `app/build/outputs/velocity/c0bd7aabc/Yakusoku-0.18.2.1-8436-arm64-v8a-debug.apk`. Unstripped binaries for each ABI are in the adjacent symbols directory. Copy them before app clean.
- aapt and BuildConfig agree on xyz.jmir.tachiyomi.mi.dev, 0.18.2.1-8436, code 132, minimum API 26. ARM64 only. ZIP CRC and unique entries passed. zipalign -c -P 16 -v 4 passed. DEX contains VelocityJni.
- 100,854,722 bytes versus retained 8419 at 100,494,195 bytes, +360,527 bytes. SHA-256 `f9dce82fd12c1026983b3d762c85626ae8e8efd67fe04fd89aea19807838fd79`.
- apksigner verified v2. Android Debug signer SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee` matches 8419.
- 22 libraries per split, 88 universal. All 21 previous ARM64 files byte-identical, including MPV, reader and SQLite. Only addition is lib/arm64-v8a/libyakusoku_core.so, 336,536 bytes uncompressed and stored. SHA-256 `4b2efb9247fff926a134a396078a601bdc2d52f5d2fbb784874eda915bc792af`. Correct machine on each split. Rust SONAME libyakusoku_core.so, dependencies libc.so and libdl.so. ARM64 DT_NEEDED names resolved to platform or packaged libraries in static inspection.
- #0112 remains open. ARM64 libarchive-jni, libffmpegkit, libffmpegkit_abidetect, libimagedecoder, libquickjs and libsqlite3x have ELF segment alignment below 16 KiB. The Rust ELF uses 16 KiB. This does not establish device compatibility. #0084 D8 metadata warnings recurred, including VelocityJni during the broad build. Keep physical, minification and release gates open. See [handoff](STAGE_V2_HANDOFF.md).
