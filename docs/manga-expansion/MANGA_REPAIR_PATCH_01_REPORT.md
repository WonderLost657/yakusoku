# Manga Repair Patch 01

## Starting point

M5 was `ea765c1d5`. Work resumed at `b8df55f62`, which already contained the initial R1A implementation. The working tree contained incomplete AniList models, queries, tests, catalogue repository and reading-rank code. They were incorporated and corrected. No rejected phone package, repository response or device log was supplied.

## Findings and changes

1. M5 rejected the 1.6 version family, required legacy content metadata and read only the legacy index. Its UI combined unrelated loader errors. R1A adds metadata-first API resolution, explicit version and archive agreement, V2 catalogue parsing, categorized diagnostics and selected 1.6 runtime contracts. The upstream comparison and limitations are in the [compatibility matrix](MANGA_EXTENSION_COMPATIBILITY_MATRIX.md). The initial local implementation lacked the 1.6 language accessor and durable extension memo. The integration pass added both, including chapter refresh, backup and migration coverage.
2. Explore routed directly to installed sources. It now uses the existing AniList client for MANGA, safe-content queries, novel exclusion, genre/status/origin filters and search. The regional labels are heuristics based on comic format and origin. Unknown classification remains possible. The new overview shares its cache with Home. Paging uses 20 works, shelves request 15, search waits 350 ms, and the repository permits two concurrent requests with 20-second timeouts and Retry-After cooldown. Stale fallback is in memory. A cold offline start cannot retrieve uncached metadata.
3. Details opens by AniList ID. It does not create a manga database row on browse or save. Saving records the ID and title in the local profile. A source match offers access to source Details where chapters and progress are managed. A match alone cannot guarantee readable pages. The existing reading profile, explicit corrections and TasteRank rank catalogue candidates independently of extension availability.
4. The original manga Hub used chip navigation, plain columns, text actions and a separate search field. The two media now share the AppBar, scrollable status tabs, search, language chips, row typography and spacing, settings and uninstall icons, primary install/update control, empty states and certificate dialog. Saveable state is separated by media. The reference anime rows are text-first and do not show package artwork. Each manager retains its repository workflow and progress reporting. Manga uses Android installation consent per package and has no bulk silent update. Its repository review, trust revocation, disabled states and source switches remain explicit.

## Live API checks

Submitted the exact production operations without accounts or installed extensions. Trending returned 15 entries, the Korean search returned 16 and the Details response matched the requested ID. These checks exercised the live GraphQL schema, independently of Android rendering. Rate-limit handling follows the [AniList guide](https://docs.anilist.co/guide/rate-limiting).

## Verification scope

The first compile exposed stale TasteRank field names in the unfinished tree. Subsequent checks caught a missing log receiver, a SQLDelight default-literal parsing error and backup call sites missing the new fields. A ranking fixture initially assigned one canonical identity to all four cases. The engine correctly excluded the saved duplicate. The test now covers four distinct works plus the duplicate case. A superseded app run was stopped while its schema inputs changed. No existing assertion was relaxed.

## Signed ARM64 candidate

- Production and test source commit `cc1a34a08af8b0a78fd6b458a226267b93615205`. The checkout had no uncommitted production changes. Gradle assembled debug in 5m 37s.
- File `app/build/outputs/manga-repair-01/yakusoku-r1-cc1a34a08-arm64-v8a-debug.apk`
- Package `xyz.jmir.tachiyomi.mi.dev`, version `0.18.2.1-8414`, code 132, min SDK 26, target SDK 36.
- APK SHA-256 `af843e25ab28cc3ebf9722fac663d7c6bca121ca5bc6488646ef8febc6736fb9`
- Debug certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`. Android build tools 35.0.1 verified APK signature scheme v2.
- aapt reported only arm64-v8a. All 21 .so files passed ELF64 machine 183 checks, including libmpv, libplayer, libimagedecoder, libarchive-jni, libsqlite3x, FFmpeg and dependencies. DEX contains the short commit, catalogue, Details, Hub and update classes. The controlled fixture is absent.
- D8 emitted 7,949 Kotlin metadata rewrite warnings in the app assembly log. Standalone fixture generation also emitted metadata warnings. This is a known toolchain risk. Signing and packaging do not establish runtime behavior.

Fixture builds 1–4 were signed and verified locally. No phone or user extension package was available. The controlled 1.5 and 1.6 fixtures use the host source API. They cannot establish third-party binary compatibility.

## Automated results

Fresh focused executions passed 186 tests with zero skips. The final app rerun reused up-to-date domain tasks. Counts below come from the module XML reports and exclude duplicate runs.

| Suite | Passed | Failed | Skipped |
|---|---:|---:|---:|
| Source API · AnilistMetadataTest | 35 | 0 | 0 |
| Domain · UnifiedReadingTest, TasteRankDomainTest and MangaFetchIntervalTest | 41 | 0 | 0 |
| App · 20 test classes including M1–M5, extension managers/loaders, profile isolation, source selection, catalogue, Discovery, backup and shared Compose controls | 110 | 0 | 0 |

The first complete app execution passed 109 of 110. MangaPersonalStageM4Test failed the hasActiveFilters assertion at line 401. The same full app selection passed unchanged on rerun. The cause remains unconfirmed. Direct SQL fixtures needed the new memo parameter before test compilation. The separate migration and reopen tests passed. This was a focused run, not the entire repository test suite.

Reproduce with the following commands from the project root.

```sh
./gradlew --offline --max-workers=3 :source-api:testDebugUnitTest --tests '*AnilistMetadataTest*'
./gradlew --offline --max-workers=3 --continue :domain:testDebugUnitTest --tests '*UnifiedReadingTest*' --tests '*TasteRankDomainTest*' --tests '*MangaFetchIntervalTest*' :app:testDebugUnitTest --tests '*Manga*Test*' --tests '*AnimeExtension*Test*' --tests '*ExtensionHubScreenModelTest*' --tests '*UnifiedReadingIntegrationTest*' --tests '*DiscoveryScreenModelTest*' --tests '*LocalProfileStoreTest*' --tests '*CinematicSharedComponentsTest*' --tests '*AdaptiveSourceSelectionTest*' --tests '*Backup*Test*'
./gradlew --offline --max-workers=3 :app:assembleDebug
bash scripts/build-manga-fixture.sh
```

## Native acceptance

No physical phone was attached. The only listed device was a stopped API 37 emulator. The Device panel returned “Agent tools failed to start (exit code 1).” Its diagnostic directory contained no current daemon log. No native screenshot, third-party DEX execution or phone acceptance is claimed. Follow [section L](../design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md).
