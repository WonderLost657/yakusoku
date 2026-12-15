# projectmem - yakusoku-repo

_Last updated: 2026-12-15_

## Project purpose
**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

## Recent issues
- [OPEN] #0089 M2 Robolectric signing fixture returned a null current signer. Four package tests failed. (open)
  - Partial attempt: Configured Robolectric ShadowSigningInfo.setSignatures, leaving production certificate validation unchanged. Added registered source lifecycle assertions.
  - Partial attempt: Six tests passed after fixing Robolectric certificate state. Discovery now sees untrusted package, but PathClassLoader registration timed out on the host JVM.
  - Partial attempt: Inject JVM fixture classloader only in test after trust gate. Production resolves classes from installed APK with identity and type checks. Native DEX gate remains.
- [OPEN] #0084 Stage H D8 8.9.32 warns during Kotlin metadata rewriting in dexBuilderDebug. Check APK and require device smoke testing. (open)
- [OPEN] #0083 RecommendationCatalogScaleTest latency assertion line 564 failed under loaded full Android suite (open)
  - Partial attempt: Shared eight regexes and deferred root parsing. Same thresholds. Targeted run still failed at 200 candidates, p95 555.642 ms vs 500 ms.
  - Partial attempt: Standalone unchanged latency method after packaging passed at N=500 median 111.082 ms and p95 325.905 ms. Gradle variability remains open.
- [OPEN] #0060 Local Anime Source refresh reaches UnsupportedOperationException during native Details playback fixture [app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt] (open)
  - Partial attempt: Connected the separate details, episode and season API methods to LocalAnimeSource's existing file readers. The native failure originated in the interface defaults.
- [OPEN] #0058 Local fixture browses successfully but Anime Details hides its episodes behind the extension-source gate [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt] (open)
  - Partial attempt: Use existing local refresh when Details opens an uninitialized local entry; bypass the extension-only empty state only for LocalAnimeSource. Online source matching is unchanged.
  - Partial attempt: Final production APK assembles and the Details test confirms the extension prompt is absent for LocalAnimeSource. Episode rendering needs the revised fixture assertion and native check.
- [OPEN] #0056 API 37 emulator displays a Yakusoku ANR on interim Stage E debug startup [docs/design/cinematic-noir-evolution/STAGE_E_REPORT.md] (open)
  - Partial attempt: New x86_64 candidate installed. Relaunch helper timed out, but the following snapshot found Home and Local Anime Source loaded the permitted fixture.
- [OPEN] #0052 Stage E emulator launch showed black screen and snapshot helper returned insufficient foreground content; cause unconfirmed [docs/design/cinematic-noir-evolution/STAGE_E_REPORT.md] (open)
- [OPEN] #0051 Player episode drawer omits watched and partial playback status and uses 32 dp bookmark controls [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/EpisodeListDialog.kt:162] (open)
  - Partial attempt: Show stored watched or elapsed state, use champagne current indicator and enlarge drawer action targets; compile and native verification pending.
  - Partial attempt: Focused Compose regression verifies watched and partial elapsed labels; drawer controls and real playback still require native checks.
- [OPEN] #0050 Player auto-hide can dismiss the open playback settings menu during interaction [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/TopRightPlayerControls.kt:98] (open)
  - Partial attempt: Pause player auto-hide while playback settings menu is expanded; clear on hide or lock. Verification pending.
  - Partial attempt: Compose test verifies menu open and selection-close callbacks; actual overlay timeout requires native playback verification.
- [OPEN] #0049 Player lock, speed, skip and episode pills render below 48 dp touch height [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/BottomLeftPlayerControls.kt:72] (open)
  - Partial attempt: Set 48 dp minimum height on lock, speed, skip and episode actions; compile and native verification pending.
  - Partial attempt: Compose tests verify 48 dp skip and episodes actions; lock and speed target sizes still need native verification.
- [OPEN] #0048 Search active-filter chips have 32 dp removal targets [app/src/main/java/eu/kanade/presentation/search/ActiveFiltersRow.kt:65] (open)
  - Partial attempt: Raised active filter chip and Clear all tap targets to 48 dp [app/src/main/java/eu/kanade/presentation/search/ActiveFiltersRow.kt]
- [OPEN] #0047 Compact Anime Details Row modifier chain is parsed as argument [app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt:607] (open)
  - Partial attempt: Combined the compact Details top and bottom padding into the Row modifier argument [app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt]
- [OPEN] #0046 Anime Details source row falls below 48 dp touch target [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt:1552] (open)
  - Partial attempt: Raised Anime Details current-source row hit area to 56 dp [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt]
- [OPEN] #0045 Explore labels personalized recommendations as seasonal trending [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryComponents.kt:433] (open)
  - Partial attempt: Renamed Explore sections to reflect ranked recommendation context and removed fallback duplicates [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryComponents.kt]
- [OPEN] #0044 Continue Watching hides Anime Details behind long press [app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt:379] (open)
  - Partial attempt: Changed Continue Watching card tap to open details and added visible Resume episode button [app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt]
  - Partial attempt: Added poster beside compact Anime Details title and extended backdrop height to contain its composition [app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt]
- [OPEN] #0036 Inferred preference rows expose spoiler-sensitive feature names before the reveal action [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt:879] (open)
  - Partial attempt: Replaced spoiler-sensitive inferred row names with a neutral label until explicitly revealed. [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt]
- [OPEN] #0032 TasteFusion profile save persists merged library and legacy feedback as explicit preferences, obscuring sync provenance [data/src/main/java/tachiyomi/data/tastefusion/TasteFusionRepositoryImpl.kt:108] (open)
  - Partial attempt: Deferred: merged explicit preferences come from user gestures that sync as separate personalization records, and derived taste snapshots remain disabled, so Phase 4 does not expose obscured provenance. Revisit before enabling snapshot/model transport. [data/src/main/java/tachiyomi/data/tastefusion/TasteFusionPipeline.kt]
- [OPEN] #0027 YTIE account sync requires verified transaction-level reconstruction and separately gated timeline payloads before enablement [app/src/main/java/eu/kanade/tachiyomi/data/accountsync/YtieSessionSyncProjection.kt] (open)
  - Partial attempt: Drafted bounded session and timeline projections, transaction reconstruction, and fixtures; both entities remain disabled pending Android verification.
  - Partial attempt: Typed portable session/timeline wire models, history+timeline gating and transaction reconstruction verified by focused unit test; two-device restore on Android still outstanding. [app/src/test/java/eu/kanade/tachiyomi/data/accountsync/YtieSessionSyncProjectionTest.kt]
- [OPEN] 2 older open issues, by id: #0022, #0001 (`get_issue(issue_id)` for details)
- [DONE] #0094 MangaRestorationTest.mangaRoutesStayOutsidePlaybackAndYtie fails at line 108 with reading observer wiring. Preserve original isolation assertion. (fixed)
  - ReadingStore moved to `data.reading`; reader, manga UI and DI no longer import `data.ytie`. Isolation assertion unchanged and passing.
- [DONE] #0093 Anime Home and Discovery observe only persisted anime profiles. A local transfer toggle can leave already displayed recommendations stale. (fixed)
  - `TasteRankRecommendationCache.transferChanges` emitted by `ReadingStore.changed()`/`setTransfer()`; Home refreshes recommendations and Explore reloads recommended rails. On-device refresh confirmation remains M4.5-04.
- [DONE] #0092 Reading consent keys used literal app_state_ rather than Preference.appStateKey. Verify backup exclusion. (fixed)
- [DONE] #0091 M4.5 app compilation overlapped MediaTaste domain edits. ReadingStore unresolved TasteScope. Rebuild all modules together. (fixed)
- [DONE] #0090 Upstream ConfigurableSource and ConfigurableAnimeSource use identical source_ID storage across profiles and media. (fixed)
- [DONE] #0088 Backup preference importer accepts app-state keys that could restore executable manga approvals. (fixed)
- [DONE] #0087 M2 controlled reader test cannot compile javax.imageio on Android unit test classpath. (fixed)
- [DONE] #0086 M2 manga language filter uses anime preference and update workers can resolve stubs before lazy discovery. (fixed)
- [DONE] #0085 M1: HomeScreen maps retained manga routes to anime destinations. Verify profile isolation before exposing them. (fixed)
- [DONE] #0082 AuthManager logs Firebase user IDs and restoration error messages. Remove identity details from diagnostics. (fixed)
- [DONE] #0081 AccountManagerTest late profile response cannot resurrect signed out account failed during full suite (fixed)
- [DONE] #0080 Full Android suite failed BehaviourSenseIntegrationAndBenchmarkTest historical migration fixture (fixed)
- ...and 65 older fixed issues not shown (`pjm search`, or `get_issue(issue_id)` via MCP)

## Decisions
- Redesign stream selection as grouped radio rows with plain metadata, preserving stream selection and playback logic. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/StreamSelectorDialog.kt]
- Retain Midnight Sakura semantic roles. Use artwork for Home and Anime Details, and flat content-first rows for search, schedule, setup and utility screens. Keep routing and authorization on existing services.
- Viewing Intelligence reads existing YTIE tables. Date-filtered historical durations cover fully contained sessions; activity buckets count starts, since stored watched intervals lack UTC endpoints. [PHASE_3_HANDOFF.md]
- Phase 4 extends FastAPI and managed PostgreSQL. Verify Firebase and Supabase identities independently; preserve separate provider principals. Preserve existing Supabase legacy sync and feedback stores as their current authorities. [PHASE_4_SYNC_ARCHITECTURE.md]
- Bind local profile slots to provider, issuer and subject; explicit guest adoption transfers slot ownership and rotates guest storage. [app/src/main/java/eu/kanade/tachiyomi/data/profile]
- Separate global inferred correction clearing from explicit feature polarity clearing. The confirmed feature reset combines those direct feature choices and preserves title feedback. Rebuild through the existing TasteRank invalidation callback. [app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt]
- Stage A defines Cinematic Noir v2 as restrained Obsidian/Graphite/Champagne with semantic contrast roles, 4 dp spacing, bounded artwork treatment and separate inspectable screen anchors; production implementation waits for user approval. [docs/design/cinematic-noir-evolution/DESIGN_SYSTEM_V2.md]
- Stage B maps Cinematic Noir v2 through explicit semantic roles and additive shape tokens; preserve legacy surface aliases to limit broad screen changes.
- Continue Watching card opens Anime Details; visible Resume episode button starts playback. Explore labels recommendations by their real ranking context.
- Stage E keeps a dedicated bottom playback strip and the existing MPV callback paths. MPV reports HUD video height and buffering. Hidden interactive regions release input while the noninteractive scrim fades. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/PlayerControls.kt]
- M1 uses one Voyager navigator, manga history for Home, local catalogue only. Scope local folder and chapter cache by profile. Milestone 5E loader retired.
- Revised M2 restores upstream Aniyomi 97414446b (exact fork base), API 1.4/1.5, Android shared packages, consented HTTPS repositories and explicit profile trust. No fixture-only production gate or discovery redesign.
- M4.5 uses additive local YTIE reading rows in the profile database. Source-local works stay separate. Reuse ContentSense, PreferenceEvidence, TasteFusionEngine and statistical TasteRank. Reading and transfer opt in independently.

## Notes
- gotcha: Projectmem regenerated #0085 for M1. Patch 01 #0085 and #0086 remain open in RELEASE_ISSUES.md and PATCH_01_REPORT.md. Keep their issue files.
- New feature: feat(manga): restore Aniyomi 97414446b loader, repositories and versioned trust [app/src/main/java/eu/kanade/domain/extension/manga/interactor/GetMangaExtensionsByType.kt]
- Stage M2 complete locally: 471/471 unit tests pass, ARM64 debug APK 0.18.2.1-8383 verified (SHA-256 b2398db59d687a1e6113c2d5faddd374e03bec37e015f62eb55c2a2d07681d73); hardware acceptance M2-01..M2-03 open. [docs/manga-expansion/STAGE_M2_REPORT.md]
- New feature: feat(manga): implement Stage M3A Cinematic Noir discovery, search and details [app/src/main/java/eu/kanade/presentation/browse/manga/BrowseMangaSourceScreen.kt]
- New feature: feat(reader): implement Stage M3B Cinematic Noir overlay, settings fix and recovery [app/src/main/java/eu/kanade/presentation/reader/PageIndicatorText.kt]
- New feature: feat(manga): refine Stage M4 library, updates, history, reading prefs and You hub [app/src/main/java/eu/kanade/presentation/components/AppBar.kt]
- New feature: feat(contentsense): map source manga metadata to work-level taxonomy (M4.5B) [app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderActivity.kt]
- New feature: feat(behavioursense): interpret repeated voluntary reading conservatively (M4.5C) [domain/src/main/java/tachiyomi/domain/behavioursense/service/ReadingEvidence.kt]
- New feature: feat(tasterank): rank M3 catalogues on Home and Explore (M4.5E) [app/src/main/java/eu/kanade/presentation/browse/manga/MangaSourcesScreen.kt]
- New feature: feat(ytie): expose manga evidence, controls, privacy and evaluation (M4.5F) [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt]
- Stage M4.5 complete locally: 452/452 executed unit/Robolectric tests pass (280 `:domain` + 57 `:source-api` + 101 `:app` + 14 isolated `RecommendationQualityEvaluationTest`), profile schema `147` → `148` clean, ARM64 debug APK 0.18.2.1-8400 verified (SHA-256 83d3e2e6813c836378e6ae68b40637b348c3fbc719bc763c7a1b73957dfe4cad); hardware acceptance M4.5-01..M4.5-05 remain open. [docs/manga-expansion/STAGE_M4_5_REPORT.md]

## Key files
- `app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt`
- `backend/app/api/v1/account_sync.py`
- `app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt`
- `app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt`
- `PHASE_5_1_REPORT.md`
- `app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt`
- `app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/account/SettingsAccountScreen.kt`
- `app/src/main/java/eu/kanade/domain/auth/service/AuthManager.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt`
- `app/src/main/java/eu/kanade/presentation/more/WatchHistoryScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchScreenModel.kt`

## Open questions
- None logged yet.
