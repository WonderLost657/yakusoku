# Stage M3 report

## Scope delivered

Stage M3 delivers **M3A (Cinematic Manga Discovery)** and **M3B (Immersive Native Reader)** using Yakusoku's existing Cinematic Noir Evolution v2 design language (`CinematicTokens`, Manrope typography roles, `CinematicMotion`, 48 dp touch targets, no runtime blur, and reduced-motion compliance) while preserving M1 navigation/profile scoping, M2 Aniyomi-compatible extension loading, Anime screens, Patch 01 Firebase auth recovery, Adaptive Source Selection, MPV playback, and the complete YTIE pipeline.

- **Baseline commit:** `41d515bd2` (`docs(memory): sync Stage M2 project memory`)
- **Stage M3 code & test commits (independently resumable checkpoints):**
  - **M3A Discovery:** `e84b27c0f` (`feat(manga): implement Stage M3A Cinematic Noir discovery, search and details`)
  - **M3B Reader:** `2df9ec37e` (`feat(reader): implement Stage M3B Cinematic Noir overlay, settings fix and recovery`)
  - **Stage M3 Verification Suite:** `68ffb24a1` (`test(manga): add Stage M3 discovery, continue reading and native reader suite`)

### M3A — Cinematic manga discovery

- **Manga Home (`MangaHomeScreenModel`, `MangaHomeComponents`, `MangaTabs`, `MangaReadingHistoryScreen`):**
  - Replaced the history-only `MangaHomeTab` with a source-capability-aware Cinematic Noir Home destination (`Yakusoku` branding via `HomeHeader`, existing Anime/Manga switcher, `HeroArtworkLayers` featured banner, `MangaQuickAccessStrip` for History, Library, Local manga, and Extension Hub).
  - Implemented `buildContinueReading` using `GetMangaHistory`, `GetChapter`, and `GetNextChapters` to surface both in-progress chapters (`Page N`) and next unread chapters (`Next: Ch. X`) while excluding completed series without fabricating total page counts or percentages. Card body opens `MangaScreen`; the explicit `Resume reading` / `Read next` button opens `ReaderActivity` at the saved chapter/page; complete history remains reachable via `MangaReadingHistoryScreen`.
  - Bounded catalogue loading (`max 3` online sources, `Semaphore(2)`, `15_000L` timeout per section) backed only by genuine source `getPopularManga` / `getLatestUpdates` capabilities and `LocalMangaSource`. Emits zero startup online requests when no online source is enabled and shows `MangaNoOnlineSourceBanner` + `LocalMangaSource` + Extension Hub / Library shortcuts.
- **Manga Explore (`MangaSourcesTab`, `MangaSourcesScreen`, `BaseMangaSourceItem`, `MangaSourcesFilterScreen`, `BrowseMangaSourceScreen`, `SourceFilterMangaDialog`):**
  - Applied Cinematic Noir layout, shared `CinematicSearchField` (`keyboardOptions` / `keyboardActions` extension in `CinematicComponents`), pinned/language source grouping, direct Extension Hub access, `LocalMangaSource` visibility, `CinematicFilterChip` Popular/Latest/Filter controls, inline pagination retry (`CinematicErrorState` / `CinematicEmptyState`), and source filter modal without invented format/ranking filters.
- **Manga Search (`GlobalMangaSearchScreen`, `MangaSearchScreenModel`, `GlobalMangaSearchToolbar`, `GlobalMangaSearchCardRow`):**
  - Reused `CinematicSearchField`, `CinematicFilterChip`, and `CinematicAsyncArtwork` with missing-artwork fallbacks; bound per-source jobs to `screenModelScope` with `cancelSearch()`, `retrySource()`, `resetFilters()`, IME Search keyboard hide, and preserved query + `LazyListState` scroll position across `MangaScreen` navigation; isolated from anime search and YTIE.
- **Manga Details (`MangaScreen`, `MangaInfoHeader`, `MangaChapterListItem`, `ChapterSettingsDialog`):**
  - Refined header with `heroScrim` + `CinematicPosterCard` (no blur), `MangaTacticalActionButton` (Favorite, Library categories, Tracking, Source browser/WebView), compact `ExpandableMangaDescription`, `CinematicGenreChip`, scanlator/translation metadata, bookmark/read/page progress indicators, `KineticDialog` default prompt, and `MangaPrimaryReadActionRow` distinguishing `Start reading`, `Continue reading · Ch. X`, `Read next chapter · Ch. X`, and `All N chapters read`. Kept permanent chapter download actions disabled (`null`).
  - Note: database `Manga` stores a single title (`Manga.title`) and `Chapter` has no standalone SQL volume column (volume labels appear in `Chapter.name` when provided by sources); existing schema was left unmodified and no fields were fabricated.

### M3B — Immersive native reader

- **Retained native reader engine:** Preserved `ReaderActivity`, `ReaderViewModel`, `PagerViewer`, `WebtoonViewer`, `ChapterLoader`, `HttpPageLoader`, `ChapterCache`, `DirectoryPageLoader`, `ArchivePageLoader`, `EpubPageLoader`, `ReaderPageImageView`, and all existing reading modes (`LEFT_TO_RIGHT`, `RIGHT_TO_LEFT`, `VERTICAL`, `WEBTOON`, `CONTINUOUS_VERTICAL`). Note: no side-by-side paired-page renderer exists in `PagerViewer` or `WebtoonViewer`; spread splitting (`dualPageSplitPaged`, `ImageUtil.splitInHalf`, `InsertPage`) is preserved without claiming paired-page support.
- **Overlay (`ReaderAppBars`, `BottomReaderBar`, `ChapterNavigator`, `PageIndicatorText`):**
  - Refined top/bottom overlay bars using `CinematicTokens` (`Canvas` 92%, `ElevatedGraphite`, hairline dividers, `AccentGold` active indicators, `tnum` typography), enlarged controls to minimum 48 dp tap targets, added direct Reader Settings buttons in both top and bottom bars, showed `"1 / 1"` page pill on single-page chapters, gated 150 ms fade transitions on `cinematicMotionEnabled()` / `LocalCinematicReducedMotion`, and removed hidden interactive controls when overlay is dismissed so touch gestures reach the page viewer unobstructed.
- **Reader settings & bug fix (`ReadingModePage`, `GeneralSettingsPage`, `ColorFilterPage`, `ModeSelectionDialog`, `ReaderPageActionsDialog`):**
  - Fixed an upstream preference-binding bug in `ReadingModePage.kt` where `pref_dual_page_split` wrote to `dualPageInvertPaged()` and `pref_dual_page_invert` wrote to `dualPageRotateToFitInvert()`; restored exact bindings to `dualPageSplitPaged()` and `dualPageInvertPaged()`. Converted dialogs and selection pills to `KineticDialog`, `CinematicFilterChip`, and `CinematicPrimaryButton` while retaining all existing preference keys, defaults, and advanced options.
- **Chapter switching, progress & recovery (`ReaderViewModel`, `ReaderActivity`, `ChapterLoader`, `PagerViewer`, `WebtoonViewer`, `reader_error.xml`):**
  - Clamped negative or out-of-bounds `requestedPage` values safely in `ChapterLoader` so invalid saved positions cannot skip or crash page restoration.
  - Suppressed synthetic smooth-scroll intermediate `onPageSelected` callbacks during initial `PagerViewer` chapter layout.
  - Added `chapterLoadGeneration` and single-flight `activeChapterLoadJob` cancellation in `ReaderViewModel` so fast prev/next chapter switches drop stale loader results, and cleared `chapterPageIndex = -1` in `loadAdjacent` before loading adjacent chapters.
  - Preserved exact visible page index across reading-mode/orientation switches even in incognito mode; suppressed history writes in incognito and ensured chapter preloading never marks chapters read or emits anime/YTIE events.
  - Added `ReaderChapterError` classification (`UNAVAILABLE_SOURCE`, `MISSING_LOCAL_FILE`, `CORRUPT_ARCHIVE_OR_MEDIA`, `EMPTY_PAGES`, `OFFLINE_OR_NETWORK`, `UNKNOWN`) and an in-reader Cinematic Noir recovery overlay (`reader_error.xml`, `Retry`, `Switch mode`, `Back`) preserving saved progress rather than finishing `ReaderActivity` immediately on initial load failure.

## Verification

All targeted `:app` automated tests executed and passed after the final code/test commit (`68ffb24a1`), and a fresh ARM64 debug APK was assembled and verified:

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

- **Executed `:app:testDebugUnitTest` suites (commit `68ffb24a1`, 27 suites, 156 passed, 0 failed, 0 skipped):**
  - **Stage M3 suites (14/14 passed):**
    - `MangaDiscoveryStageM3Test` (8/8): Home hero/no-online-source fallback/catalogue rails, Explore & Hub controls, Manga Details primary CTA progression & zero download controls, `ContinueReading` in-progress vs next-chapter vs completed distinction, Continue Reading Details/Resume routing, Global Search per-source retry/filter/cancellation/anime isolation, Manga Home empty state.
    - `MangaReaderStageM3Test` (6/6): `ReadingModePage` split/invert preference binding fix, `ReaderViewModel` incognito isolation/completion/error classification, `ReaderAppBars` & `BottomReaderBar` visibility + reduced-motion gating, `ReadingMode` flags/viewer mapping, per-profile `ChapterCache` isolation, `ChapterLoader` invalid-page clamping + directory `BitmapFactory` image decoding.
  - **Retained M1/M2 & integration suites (142/142 passed):**
    - `MangaExtensionTest` (8/8), `MangaRestorationTest` (5/5), `MangaDownloadNotifierTest` (3/3), `MangaDownloadRegressionTest` (6/6), `BackupSourceMappingTest` (2/2).
    - `AnimeExtensionManagerTest` (3/3), `AnimeExtensionLoaderTest` (1/1), `AndroidAnimeSourceManagerTest` (4/4), `ExtensionHubScreenModelTest` (10/10), `AnimeExtensionStoreServiceTest` (2/2).
    - `AuthManagerTest` (23/23), `AccountManagerTest` (10/10), `LocalPrincipalResolverTest` (2/2), `LocalProfileStoreTest` (4/4), `AccountSyncStoreTest` (4/4), `ProfileImageCacheTest` (1/1).
    - `YtieEngineAndStorageTest` (16/16), `YtiePerformanceBenchmarkTest` (1/1), `YtieSessionSyncProjectionTest` (1/1), `AdaptiveSourceSelectionTest` (8/8), `AnimeDetailsMetadataAndSourceTest` (9/9), `EpisodeDiscoveryIndependenceTest` (8/8).
    - `AdaptiveNavigationAndLayoutTest` (4/4), `HistoryRemovalNavigationTest` (6/6), `SettingsNavigationTest` (1/1).
- **Unmodified upstream/baseline modules (`UP-TO-DATE` in Gradle run, unchanged since M2 `08:07Z` pass):** `:domain` (26 suites, 272 passed), `:source-api` (4 suites, 57 passed). Combined regression tally: **485 passed (156 freshly executed in `:app` + 329 up-to-date in `:domain`/`:source-api`), 0 failed, 0 skipped**.
- **Debug APK artifact (built directly from commit `68ffb24a1`):**
  - Paths: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` and staged copy `app/build/outputs/manga-m3/yakusoku-m3-arm64-v8a-debug.apk` (95.4 MiB / 100,051,827 bytes).
  - Package identity: `xyz.jmir.tachiyomi.mi.dev`, `versionCode=132`, `versionName=0.18.2.1-8389`, `minSdkVersion=26`, `targetSdkVersion=36`, `compileSdkVersion=36`.
  - ABI & native libraries: `arm64-v8a` (21 `.so` binaries including `libmpv.so`, `libimagedecoder.so`, `libarchive-jni.so`, `libconscrypt_jni.so`, `libandroidx.graphics.path.so`, `libquickjs.so`, `libsqlite3x.so`, FFmpeg libs).
  - `apksigner` v2 verified: Signer #1 `C=US, O=Android, CN=Android Debug`, certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`, SHA-1 `5c84d2e43d6c734df9b421d35eed3362fdf5babe`.
  - APK SHA-256: `317a504fc57504242d3f82473a2175a5493db44fa5599ae18ba77ae5fda49818`.

## Verification limitations and carried risks

- **No physical device / emulator attached:** `adb devices` reported no attached devices during M3, so **live Android `ReaderActivity` surface rendering, subsampling decode on hardware GPUs, gesture/volume-key responsiveness, rotation/process-death recreation, TalkBack traversal, and native `ChildFirstPathClassLoader` DEX execution remain unverified on hardware** (`M1-02`, `M2-01..M2-03`, `M3-01`, `M3-02`). Robolectric `BitmapFactory` tests verify stream decode logic and state machines but do not replace physical device testing.
- **Unchanged open items:** Startup ANR investigations (`#0052`, `#0056`), D8 Kotlin metadata rewrite warnings during `dexBuilderDebug` (`#0084`, observed across `AboutScreen`, `MainActivity`, tracker interceptors), legacy recommendation benchmark variability (`#0083`), hosted account sync (`#0027`), and Patch 01 physical device confirmation (`#0085`, `#0086`) remain open in [the release register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md).
- **Explicit non-goals retained:** No permanent chapter downloads, ads, MTIE, adaptive manga ranking, manga synchronization, live third-party source bundling, commit pushes, or M4 library/updates work were performed.
