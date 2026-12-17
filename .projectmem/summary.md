# projectmem - yakusoku-repo

_Last updated: 2026-12-17_

## Project purpose
**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

## Recent issues
- [OPEN] #0109 MangaLibraryUpdateJob per-title catch(Throwable) includes cancellation in ordinary update failures. Test cancellation before notification or persistence. [app/src/main/java/eu/kanade/tachiyomi/data/library/manga/MangaLibraryUpdateJob.kt:299] (open)
- [OPEN] #0108 Schema 34 clean mangas/chapters memo defaults to TEXT '{}', migration 33.sqm to BLOB x'7b7d'. Strict schema parity fails. Reopen and explicit bindings separate from default storage. [data/src/main/sqldelight/migrations/33.sqm:1] (open)
  - Partial attempt: Schema 35 uses CAST BLOB and transactionally stages dependent rows. Strict Python upgrade checker passes 24–35 and clean 34.
  - Failed attempt: Generated migration expands mangas_categories.* to include legacy last_modified_at absent on clean 34. Raw SQL pass insufficient.
  - Failed attempt: Robolectric both-layout fixture failed getBlob memo comparison at MangaRestorationTest:273. Investigate old TEXT storage on framework.
- [OPEN] #0106 MangaCatalogRepository.fetchDedupedPage returns stale items without status on request failure. Search and section grids cannot announce cached results or retry that page explicitly. (open)
- [OPEN] #0105 MangaExploreModel computes more from filtered list size. A full page shortened by safety or region filtering can hide later safe pages. Verify with synthetic pageInfo. [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/manga/MangaExplore.kt:136] (open)
- [OPEN] #0104 CatalogueDetails withTimeoutOrNull(8000) treats source timeout as no match. Distinguish timeout in V9 without changing matching rules. [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/manga/CatalogueDetails.kt:175] (open)
- [OPEN] #0103 TasteFusionPipeline reads full inputs before no-op and fingerprints counts/maxima. Same-count replacement or failed reads may yield stale or incomplete profiles. Needs fault tests. [app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt:112] (open)
- [OPEN] #0102 PlayerActivity.copyFontsDirectory leaves stream pairs without use and writes MPV properties from an unowned IO scope. Verify FD growth and late callbacks before release. [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerActivity.kt:574] (open)
- [OPEN] #0093 Anime Home and Discovery observe only persisted anime profiles. A local transfer toggle can leave already displayed recommendations stale. (open)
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
- [OPEN] 8 older open issues, by id: #0046, #0045, #0044, #0036, #0032, #0027, #0022, #0001 (`get_issue(issue_id)` for details)
- [DONE] #0110 Velocity JNI strict Clippy rejects six constant chunks_exact loops. [native/velocity-jni/src/lib.rs:125] (fixed)
- [DONE] #0107 check_upgrades.py fails chapters.memo comparison against schema 34. Inspect historical migration range in diagnostic. [docs/design/cinematic-noir-evolution/check_upgrades.py:58] (fixed)
- [DONE] #0101 P2D broad regression failed MangaPersonalStageM4Test.libraryPreservesCustomCategoriesFilteringSortingDisplayModesAndBulkActions (fixed)
- [DONE] #0100 MangaExploreModelTest timeout waiting for main-thread loading state after releasing canceled request (fixed)
- [DONE] #0099 MediaSelectorTest frozen-clock selection assertion fails in both orientations at line 43 (fixed)
- [DONE] #0098 AccountSyncModule requests unbound AccountSyncPolicy when opening Firebase AccountJournalSection (fixed)
- [DONE] #0097 Patch 02: Accounts and Firebase settings crash on phone opening routes in 8414 (fixed)
- [DONE] #0096 R1A Source lacks upstream getLang, adapter loses language, and 1.6 memo does not survive database mapping. (fixed)
- [DONE] #0095 R1 resume after b8df55f62. Verify extension compatibility, complete independent manga discovery and Hub parity. (fixed)
- [DONE] #0094 MangaRestorationTest.mangaRoutesStayOutsidePlaybackAndYtie fails at line 108 with reading observer wiring. Preserve original isolation assertion. (fixed)
- ...and 75 older fixed issues not shown (`pjm search`, or `get_issue(issue_id)` via MCP)

## Decisions
- ...1 earlier decision not shown (`pjm search`, or `search_events(query)` via MCP)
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
- R1 stores AniList manga bookmarks in profile preferences. Keep source favorites, progress and categories keyed to real manga rows only.
- Patch 02 keeps one Voyager host. A destination transition drives tab content, selector and navigation. Preserve explicit Anime search returns and keep one active set of pages per Manga tab.
- V1 design only: gate coarse direct JNI batches behind Kotlin reference parity and ≥20% end-to-end benefit or documented exception. Prioritize normalization and SQL profiling. No production port approved.

## Notes
- gotcha: M4 Library filter assertion at MangaPersonalStageM4Test.kt:401 failed once in a broad run, passed unchanged on full rerun. Cause unconfirmed.
- New feature: feat(home): add accessible Cinematic Duality phone and rail selectors (P2B) [app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt]
- New feature: feat(home): coordinate media transitions and retain tab catalogues (P2C) [app/src/main/java/eu/kanade/presentation/theme/CinematicTabContent.kt]
- gotcha: Patch 02 assembleDebug again reports #0084 D8 Kotlin metadata warnings including HomeScreen. Keep runtime acceptance open.
- Patch 02 source 204363f8b, signed ARM64 debug 8419 verified. Final 179/179 passed, 0 skips. #0097 phone confirmation and native motion review block Project Velocity.
- gotcha: Velocity V1 phone confirmation covers manga repairs, account settings and switching only. #0097 closed. Native visual, startup, recovery, extension, reader, player and upgrade gates remain open.
- Velocity V1 baseline e31524955. Domain 74, app measurement 37 and stability 82 passed in overlapping runs. Backend 15 SQLite and 3 isolated PG16 passed. Schema check through 34 exposes #0108. No Rust or device timing. See docs/project-velocity/STAGE_V1_HANDOFF.md.
- gotcha: rustup 1.99.1 installation reported a self-update chmod error after toolchain install. Verified installed Android std targets separately with rustup target list.
- New feature: feat(velocity): bound differential execution and keep Kotlin authoritative (V2D) [app/src/main/java/eu/kanade/tachiyomi/velocity/Velocity.kt]
- New feature: feat(velocity): normalize bounded sparse catalogue vectors in shadow (V2E) [app/src/main/java/eu/kanade/tachiyomi/velocity/SparseWire.kt]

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
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt`
- `app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt`
- `app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt`
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/account/SettingsAccountScreen.kt`
- `app/src/main/java/eu/kanade/domain/auth/service/AuthManager.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt`
- `app/src/main/java/eu/kanade/presentation/more/WatchHistoryScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt`
- `docs/design/cinematic-noir-evolution/check_upgrades.py`

## Open questions
- None logged yet.
