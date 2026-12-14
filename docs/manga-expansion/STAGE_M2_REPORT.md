# Stage M2 report

## Scope delivered

Stage M2 restores Aniyomi-compatible online manga extension loading, repository management, source registration, and Extension Hub integration while preserving Yakusoku's anime stack, Patch 01 account repairs, Adaptive Source Selection, YTIE isolation, profile scoping, and Cinematic Noir design tokens.

- **Upstream reference:** [Aniyomi `97414446b8a95994c72dd33c41c971a89d4d25b8`](https://github.com/aniyomiorg/aniyomi/tree/97414446b8a95994c72dd33c41c971a89d4d25b8) (Apache License 2.0, identical to the parent of Yakusoku's first custom commit; root `LICENSE` retained).
- **Retained upstream contracts reused verbatim or with minimal boundary adaptations:**
  - `source-api`: `MangaSource`, `CatalogueSource`, `HttpSource`, `ParsedHttpSource`, `SourceFactory`, `UnmeteredSource`, `ResolvableSource`, and `ConfigurableSource` (only adapted in `ConfigurableSource.kt` to use `manga_source_<id>` keys scoped via `MangaSourcePreferenceScope(profile.active.slot)`).
  - `data` & `domain`: `extension_repos.sq`, `MangaExtensionRepoRepositoryImpl`, `ExtensionRepoService`, `DomainModule` bindings, `MangaExtension`, `MangaLoadResult`, `TrustMangaExtension`.
  - Reader & catalogue consumers: `MangaSourcesTab`, `MangaSourcesScreenModel`, `MangaSourcesFilterScreenModel`, `BrowseMangaSourceScreen`, `GlobalMangaSearchScreen`, `MangaSearchScreenModel`, `MangaScreen`, `MangaLibraryTab`, `MangaUpdatesTab`, `ChapterLoader`, `HttpPageLoader`, `ChapterCache`.
- **Restored and adapted components (`a0ef2337d`, `5eac67c93`, plus `MangaSourceExtensions.getNameForMangaInfo()` language fix):**
  - `MangaExtensionLoader`: feature `tachiyomi.extension`, metadata (`tachiyomi.extension.class`, `tachiyomi.extension.nsfw == 0`), relative/semicolon-separated entry points, `ChildFirstPathClassLoader` with parent-first linkage fallback, `MangaSource`/`SourceFactory`, API versions `1.4.N` and `1.5.N`, unique nonzero `CatalogueSource` validation.
  - `MangaExtensionApi`: upstream `index.min.json` DTO mapping, icon/APK path derivation, HTTPS-only `index.min.json`, no redirects, bounded index (8 MiB) and APK (64 MiB) reads.
  - `MangaExtensionManager`: lazy `start()` (no eager startup scan), package broadcast listener, single-flight generation-checked discovery, duplicate source ID rejection (`withoutConflicts()`), per-build trust (`pkg:versionCode:signer:lastUpdateTime`), per-repository approval (`baseUrl#fingerprint`), pre-install archive/signer/version verification (`validArchive`), and Android `FileProvider` `ACTION_VIEW` handoff.
  - `AndroidMangaSourceManager`: preserves built-in `LocalMangaSource` alongside trusted `installedExtensionsFlow` sources, upserts `StubMangaSource`, filters `disabledMangaSources()`, and falls back to `StubMangaSource` when disabled, revoked, or uninstalled.
  - `ExtensionHubScreen` & `MangaHub`: adds top-level `Anime` / `Manga` tabs inside `ExtensionHubScreen(startManga)`, keeping `AnimeExtensionManager` and `MangaExtensionManager` completely separate. `MangaSourcesTab` links directly to `ExtensionHubScreen(startManga = true)`.
  - `MangaLibraryUpdateJob`, `MangaMetadataUpdateJob`, `DeepLinkMangaScreenModel`, and `MangaSourceExtensions.getNameForMangaInfo()`: gated on `canShowLocalProfile`, `sourceManager.isInitialized`, and `SourcePreferences.mangaLanguages()`.

## Unavoidable deviations from upstream

1. **Lazy package discovery:** `MangaExtensionManager.start()` is invoked lazily when manga sources or the Hub are accessed rather than eagerly in `AppModule` startup, avoiding regressions on open startup ANR issues (`#0052`, `#0056`).
2. **Explicit build trust & repo approval:** `TrustMangaExtension` binds package name, version code, single current SHA-256 signer, and `lastUpdateTime` in `manga_apk_approvals`, and `approvedMangaRepos()` gates repository index fetches separately from `MangaExtensionRepoRepository` SQL rows. `PreferenceRestorer` excludes `app_state_*` keys so backup restores cannot grant executable approvals.
3. **Standard Android installer only:** Uses Android `ACTION_VIEW` via `FileProvider` and `ACTION_DELETE`; omits Shizuku and silent/private installers.
4. **Profile-scoped source preferences & language keys:** `MangaSourcePreferenceScope` prefixes `manga_source_<id>` by active profile slot instead of sharing `source_<id>` with anime; manga filters and `getNameForMangaInfo()` read `mangaLanguages()` instead of anime `enabledLanguages()`.
5. **Online-first reading preserved:** No chapter download UI or download queue screens are restored; `MangaScreen` and `MangaLibraryTab` keep download triggers disabled (`null`).

## Verification

All targeted unit, integration, and Robolectric tests passed after the final code edit, and a fresh ARM64 debug APK was assembled and verified:

```sh
./gradlew --offline --max-workers=2 :domain:testDebugUnitTest :source-api:testDebugUnitTest :app:testDebugUnitTest \
  --tests '*Manga*' \
  --tests '*AnimeExtension*' \
  --tests '*ExtensionHub*' \
  --tests '*AndroidAnimeSourceManager*' \
  --tests '*BackupSourceMappingTest*' \
  --tests '*HistoryRemovalNavigationTest*' \
  --tests '*AdaptiveNavigationAndLayoutTest*' \
  --tests '*AuthManagerTest*' \
  --tests '*AccountManagerTest*' \
  --tests '*LocalPrincipalResolverTest*' \
  --tests '*LocalProfileStoreTest*' \
  --tests '*AccountSyncStoreTest*' \
  --tests '*Ytie*' \
  --tests '*AdaptiveSourceSelectionTest*' \
  --tests '*AnimeDetailsMetadataAndSourceTest*' \
  --tests '*EpisodeDiscoveryIndependenceTest*' \
  --tests '*ProfileImageCacheTest*' \
  :app:assembleDebug
```

- **Automated test results (0 skipped, 0 failures, 0 errors):**
  - `:domain`: 26 suites, 272 passed.
  - `:source-api`: 4 suites, 57 passed.
  - `:app`: 25 suites, 142 passed (471 total tests passed across all three modules), including:
    - `MangaExtensionTest` (8/8): invalid package/API/NSFW rejection, HTTPS repo consent & index validation, install/update archive & signer validation, untrusted discovery -> trust -> enable/disable -> revoke -> uninstall lifecycle, profile/build-scoped trust, `MangaSourcePreferenceScope` & `mangaLanguages()` & `getNameForMangaInfo()`, `AndroidMangaSourceManager` registration/disable/stub fallback, and `Catalogue` HTTP source -> `HttpPageLoader` -> 4-page preload -> `ChapterCache` isolation -> native Robolectric `BitmapFactory.decodeStream` decode & retry.
    - `MangaRestorationTest` (5/5), `BackupSourceMappingTest` (2/2), `MangaDownloadRegressionTest` (6/6), `MangaDownloadNotifierTest` (3/3).
    - `AnimeExtensionManagerTest` (3/3), `AnimeExtensionLoaderTest` (1/1), `AndroidAnimeSourceManagerTest` (4/4), `ExtensionHubScreenModelTest` (10/10), `AnimeExtensionStoreServiceTest` (2/2).
    - `AuthManagerTest` (23/23), `AccountManagerTest` (10/10), `LocalPrincipalResolverTest` (2/2), `LocalProfileStoreTest` (4/4), `AccountSyncStoreTest` (4/4), `ProfileImageCacheTest` (1/1).
    - `YtieEngineAndStorageTest` (16/16), `YtiePerformanceBenchmarkTest` (1/1), `YtieSessionSyncProjectionTest` (1/1), `AdaptiveSourceSelectionTest` (8/8), `AnimeDetailsMetadataAndSourceTest` (9/9), `EpisodeDiscoveryIndependenceTest` (8/8).
    - `AdaptiveNavigationAndLayoutTest` (4/4), `HistoryRemovalNavigationTest` (6/6), `SettingsNavigationTest` (1/1).
- **Controlled APK fixture (`scripts/build-manga-fixture.sh`):** `app/build/outputs/manga-m2/fixture/apk/fixture-1.apk` and `fixture-2.apk`, signed by `CN=Android Debug` (`62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`), matching `repo.json` and `index.min.json`.
- **Debug APK artifact:**
  - Paths: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` and staged copy `app/build/outputs/manga-m2/yakusoku-m2-arm64-v8a-debug.apk` (95.3 MiB).
  - Package: `xyz.jmir.tachiyomi.mi.dev`, `versionCode=132`, `versionName=0.18.2.1-8383`.
  - Native libraries verified: `lib/arm64-v8a/libmpv.so`, `libimagedecoder.so`, `libarchive-jni.so`, `libconscrypt_jni.so`, `libandroidx.graphics.path.so`, FFmpeg libs.
  - `apksigner` v2 verified (1 signer: `CN=Android Debug`, SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`, SHA-1 `5c84d2e43d6c734df9b421d35eed3362fdf5babe`).
  - APK SHA-256: `b2398db59d687a1e6113c2d5faddd374e03bec37e015f62eb55c2a2d07681d73`.

## Remaining limitations and pending acceptance

Automated Robolectric tests inject the JVM test classloader after the trust gate (`MangaExtensionTest`), so **native Android DEX loading (`ChildFirstPathClassLoader`), system package install/uninstall dialogs, real HTTP provider compatibility, and native `ReaderActivity` visual rendering are NOT yet verified on hardware**. The unreliable emulator was intentionally not exercised. See [the release register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md) (`M2-01`, `M2-02`, `M2-03`, `M1-02`, `#0084`, `#0083`, `#0052`, `#0056`, `#0027`, Patch 01 `#0085`/`#0086`) and [the M2 handoff](STAGE_M2_HANDOFF.md).
