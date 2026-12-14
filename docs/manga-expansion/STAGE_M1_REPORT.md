# Stage M1 report

## Scope delivered

The native shell exposes Anime and Manga with five positions and shared You. Manga Home uses the retained history and resume screen. Explore opens the built-in local source, pin/filter controls, catalogue and search. Details, favorite, categories, chapter list, reader intent, reading progress, history and chapter updates use existing implementations. Anime Schedule retains its notification action. Manga notifications use a distinct action.

Milestone 5E disabled online extensions and later commits removed their loader and management UI. No live online catalogue, extension installation or HTTP reading is claimed. No provider was added. No new reader, sync transport or intelligence engine was introduced. No M2 work was started.

## Verification

The five MangaRestorationTest cases exercise Voyager mode and destination restoration, separate preferences, local search and details, directory chapter/page enumeration, reader intent extras, SQLDelight progress and history after reopening, updates, a second profile, SQLite integrity and foreign keys. The YTIE check inspects route wiring and imports. It does not measure a live viewing session. The synthetic page fixture tests enumeration, not image decoding.

Two early runs saw stale symbols because edits overlapped Gradle compilation. The first complete app run passed 135 of 140 tests. The five failures were positional arguments in MangaDownloadRegressionTest after the optional profile argument was added. Commit 246ffbd49 moves it after existing parameters without changing assertions.

## Final run at 08efce443

Gradle completed successfully. JUnit XML reports 159 app tests in 22 suites, 272 domain tests and 57 source API tests. All 488 passed with no skips. This includes all six MangaDownloadRegressionTest cases, adaptive navigation, legacy history, cached Firebase, ownership, sync storage, profile images, anime metadata, playback routing and capabilities, YTIE storage and Adaptive Source Selection. The PlayerViewModel wildcard matched no additional suite.

```sh
./gradlew --offline --max-workers=2 :domain:testDebugUnitTest :source-api:testDebugUnitTest :app:testDebugUnitTest \
  --tests '*MangaRestorationTest' \
  --tests '*HistoryRemovalNavigationTest' \
  --tests '*AdaptiveNavigationAndLayoutTest' \
  --tests '*AuthManagerTest' \
  --tests '*AccountManagerTest' \
  --tests '*LocalPrincipalResolverTest' \
  --tests '*LocalProfileStoreTest' \
  --tests '*Milestone35A1Test' \
  --tests '*Milestone35A2Test' \
  --tests '*AccountUiTest' \
  --tests '*PremiumAccountUiTest' \
  --tests '*AccountSyncStoreTest' \
  --tests '*Milestone35A6Test' \
  --tests '*YtieEngineAndStorageTest' \
  --tests '*AdaptiveSourceSelectionTest' \
  --tests '*AnimeDetailsMetadataAndSourceTest' \
  --tests '*EpisodeDiscoveryIndependenceTest' \
  --tests '*PlayerViewModel*Test' \
  --tests '*MangaDownload*Test' \
  --tests '*ProfileImageCacheTest' \
  --tests '*PlaybackRoutingRegressionTest' \
  --tests '*PlaybackEngineCapabilityTest' :app:assembleDebug
```

The staged debug artifact is `app/build/outputs/manga-m1/yakusoku-m1-arm64-v8a-debug.apk` (ignored build output). Android Build Tools 35.0.1 aapt identified xyz.jmir.tachiyomi.mi.dev, version 0.18.2.1-8378, code 132, arm64-v8a only. apksigner verified APK Signature Scheme v2 with one Android Debug signer matching Patch 01. ZIP integrity passed and lib/arm64-v8a/libmpv.so is present.

- Certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`
- APK SHA-256 `e5b3b6e7b4f2bacd482094dd78cd66dd6923fb8761d429eb1e71aeca7b8ce959`

## Outstanding acceptance

The [release register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md) remains authoritative. D8 metadata rewrite warnings recurred. Startup ANRs, catalogue latency, native MPV, visual acceptance, hosted replay, cached Firebase on hardware, adaptive playback attribution and production rollout remain open. No physical device was available. See [preservation checks](MANGA_FUNCTIONAL_PRESERVATION.md) and [handoff](STAGE_M1_HANDOFF.md).
