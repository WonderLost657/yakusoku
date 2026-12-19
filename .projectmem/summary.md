# projectmem - yakusoku-repo

_Last updated: 2026-12-19_

## Project purpose
**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

## Recent issues
- [OPEN] #0128 V7 :app:processBenchmarkGoogleServices fails. Local Google Services configuration has no client for xyz.jmir.tachiyomi.mi.benchmark. Need authorized isolated benchmark configuration before minified verification. (open)
  - Failed attempt: V8 bc1e47569 offline benchmark assembly failed before shrinking. No matching client for xyz.jmir.tachiyomi.mi.benchmark.
- [OPEN] #0127 V7 mixed app host suite Temurin 17.0.14+7 SIGSEGV in libjvm Node::uncast after 218 passes during RecommendationCatalogScaleTest. Investigate JIT and rerun unchanged. (open)
  - Failed attempt: Temurin 17.0.14 mixed debug run aborted with SIGSEGV on C2 CompilerThread1 compiling Robolectric SQLiteStatement executeUpdateDelete. 218 printed passes, scale test interrupted.
- [OPEN] #0112 Six unchanged ARM64 ELFs have LOAD alignment below 16 KiB in 8436: archive-jni, ffmpegkit, ffmpegkit_abidetect, imagedecoder, quickjs, sqlite3x. ZIP aligns. Confirm runtime on 16 KiB hardware before release. (open)
- [OPEN] #0106 MangaCatalogRepository.fetchDedupedPage returns stale items without status on request failure. Search and section grids cannot announce cached results or retry that page explicitly. (open)
- [OPEN] #0105 MangaExploreModel computes more from filtered list size. A full page shortened by safety or region filtering can hide later safe pages. Verify with synthetic pageInfo. [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/manga/MangaExplore.kt:136] (open)
- [OPEN] #0104 CatalogueDetails withTimeoutOrNull(8000) treats source timeout as no match. Distinguish timeout in V9 without changing matching rules. [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/manga/CatalogueDetails.kt:175] (open)
- [OPEN] #0102 PlayerActivity.copyFontsDirectory leaves stream pairs without use and writes MPV properties from an unowned IO scope. Verify FD growth and late callbacks before release. [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerActivity.kt:574] (open)
  - Partial attempt: V8D copy streams closed on success and failures in PlayerFileCopyTest. Lifecycle child now dispatches final guard and MPV calls on main. Device FD and destruction checks pending.
- [OPEN] #0093 Anime Home and Discovery observe only persisted anime profiles. A local transfer toggle can leave already displayed recommendations stale. (open)
- [OPEN] #0089 M2 Robolectric signing fixture returned a null current signer. Four package tests failed. (open)
  - Partial attempt: Configured Robolectric ShadowSigningInfo.setSignatures, leaving production certificate validation unchanged. Added registered source lifecycle assertions.
  - Partial attempt: Six tests passed after fixing Robolectric certificate state. Discovery now sees untrusted package, but PathClassLoader registration timed out on the host JVM.
  - Partial attempt: Inject JVM fixture classloader only in test after trust gate. Production resolves classes from installed APK with identity and type checks. Native DEX gate remains.
- [OPEN] #0084 Stage H D8 8.9.32 warns during Kotlin metadata rewriting in dexBuilderDebug. Check APK and require device smoke testing. (open)
- [OPEN] #0083 RecommendationCatalogScaleTest latency assertion line 564 failed under loaded full Android suite (open)
  - Failed attempt: V4H 3be691df1 mixed selection reproduced RecommendationCatalogScaleTest LATENCY failure. Preserve limits. Run same test separately after build.
  - Partial attempt: Unmodified RecommendationCatalogScaleTest.LATENCY passed alone with one worker at 3be691df1. Mixed N=29 P95 687.826516 ms failed. Leave intermittent #0083 open.
  - Partial attempt: V8 independent 512 MiB JVM N=500 P95 51.266/53.222/57.870 ms after assembly, 136.067 during dexing, mixed 401.158. Limits unchanged. No causal closure.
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
- [DONE] #0131 MetadataCacheInterceptor stale lookup catches Exception and replaces cancellation with initial IOException. Restrict fallback handling to IO failures. [core/common/src/main/java/eu/kanade/tachiyomi/network/interceptor/MetadataCacheInterceptor.kt:82] (fixed)
- [DONE] #0130 V8D cancelled chapter remains Loading, blocking preload. Overlapping loads can recycle each other before completion. [app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/ChapterLoader.kt:45] (fixed)
- [DONE] #0129 ChapterLoader leaves failed loaders assigned, then retry replaces them without recycling HTTP scope or archive. Cancellation can publish Error. [app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/ChapterLoader.kt:66] (fixed)
- [DONE] #0126 Journal pool exhaustion propagates SQLAlchemy TimeoutError or becomes 401 during legacy journal authentication (fixed)
- [DONE] #0125 Legacy SyncService.push_changes uses 407 driver calls for 200 library and 200 progress keys under one lock (fixed)
- [DONE] #0124 V5 synthetic rollback-journal test locked a reader behind full deletion at 10k rows. Test simultaneous read with bounded write and full deletion recovery separately. (fixed)
- [DONE] #0123 VelocityIdentityTest cannot import java.lang.management on Android test compile classpath. Use existing reflective host instrumentation. (fixed)
- [DONE] #0122 MangaExploreModelTest initial request start timed out at line 44 in mixed app suite. Unlike later waits the first wait does not drain the Robolectric main looper. [app/src/test/java/eu/kanade/tachiyomi/ui/discovery/manga/MangaExploreModelTest.kt:44] (fixed)
- [DONE] #0121 Mixed app rerun failed MangaAdaptiveSourceSelectionTest after rapid dispose. Expected empty URL but observed /late. Initial mixed run passed. [app/src/test/java/eu/kanade/tachiyomi/ui/entries/manga/MangaAdaptiveSourceSelectionTest.kt:739] (fixed)
- [DONE] #0120 MediaSelectorTest.kt:61 DpRect.width unresolved during V4 layout check. Use right minus left. [app/src/test/java/eu/kanade/tachiyomi/ui/home/MediaSelectorTest.kt:61] (fixed)
- ...and 96 older fixed issues not shown (`pjm search`, or `get_issue(issue_id)` via MCP)

## Decisions
- ...8 earlier decisions not shown (`pjm search`, or `search_events(query)` via MCP)
- Continue Watching card opens Anime Details; visible Resume episode button starts playback. Explore labels recommendations by their real ranking context.
- Stage E keeps a dedicated bottom playback strip and the existing MPV callback paths. MPV reports HUD video height and buffering. Hidden interactive regions release input while the noninteractive scrim fades. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/PlayerControls.kt]
- M1 uses one Voyager navigator, manga history for Home, local catalogue only. Scope local folder and chapter cache by profile. Milestone 5E loader retired.
- Revised M2 restores upstream Aniyomi 97414446b (exact fork base), API 1.4/1.5, Android shared packages, consented HTTPS repositories and explicit profile trust. No fixture-only production gate or discovery redesign.
- M4.5 uses additive local YTIE reading rows in the profile database. Source-local works stay separate. Reuse ContentSense, PreferenceEvidence, TasteFusionEngine and statistical TasteRank. Reading and transfer opt in independently.
- R1 stores AniList manga bookmarks in profile preferences. Keep source favorites, progress and categories keyed to real manga rows only.
- Patch 02 keeps one Voyager host. A destination transition drives tab content, selector and navigation. Preserve explicit Anime search returns and keep one active set of pages per Manga tab.
- V1 design only: gate coarse direct JNI batches behind Kotlin reference parity and ≥20% end-to-end benefit or documented exception. Prioritize normalization and SQL profiling. No production port approved.
- V2 opt-in native builds package all splits, while synthetic sparse L2 comparisons keep Kotlin authoritative. No startup hook, live data, ranking activation or V3 approval.
- V3 uses an isolated Python research workspace with synthetic data. Keep Kotlin statistical ranking authoritative and physical, minified and learned activation gates open.
- V3 keeps optimized Kotlin statistical ranking. Five host JVMs at 240 rows measured 11.708 ms original, 4.631 optimized and 4.075 hybrid. Native gains fell below 20% and reversed at 5k. Host-only MMR. No learned activation or V4.
- Velocity V4 keeps statistical Kotlin. Only exact-time repeats may reuse a pipeline checkpoint backed by SQLDelight notifications and current ownership/settings. Rebuild after time or data changes. Retain independent local reading projection. No new JNI or V5.
- Velocity V5 keeps SQLDelight and Kotlin. One storage snapshot, canonical-only pages when local ID is null, 200-key transaction reads and per-call creator reuse. No new JNI, schema or V6 changes.
- V6 retains FastAPI, asyncpg, private journal schema 0003 and V5 APK. Batch owner-scoped legacy reads, group journal keys, skip replay reads and return 503 on pool exhaustion. No native or hosted rollout.
- V7 retains ordered source/download warmup, drops explicit database lookups, starts widgets in process scope on Default, projects update IDs and draws the tab underline. No profile regeneration, native replacement or Android speed claim without device evidence.

## Notes
- V2 source c0bd7aabc signed ARM64 debug 8436 verified. 22 libs, prior 21 unchanged. 90 app, 65 domain, 4 Rust passed. Sparse L2 240 rows host Kotlin 0.237 ms vs native total 0.567 ms. Keep Kotlin. #0112, #0084, physical and minified acceptance pending. See docs/project-velocity/STAGE_V2_HANDOFF.md.
- New feature: feat(ytie): replay Kotlin synthetic contracts in Python and compare statistical rankings (V3C) [ytie/catalogue.py]
- V3 source 563c71d70 signed ARM64 8443. 135 app, 74 domain, 8 comparison, 4 Python and 6 Rust passed. #0114 dispatch fix. Physical JNI, upgrade, minified, #0083, #0084 and #0112 pending. See docs/project-velocity/STAGE_V3_HANDOFF.md.
- New feature: feat(home): float the centered Cinematic Duality capsule in its existing slot (V4G.1) [app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt]
- V4 APK 8457 at 49795cb6f verified. App 164, domain 76, comparison 8, Python 8, Rust 6 passed. 40 unified exchanges matched. #0083 failed then passed. #0084, #0112 and physical gates remain. See docs/project-velocity/STAGE_V4_HANDOFF.md.
- V5 source 018c547e2 signed ARM64 8466 verified. App 234, domain 160, comparison 8, Python 8, Rust 6 and paired event probe passed. All 40 unified cases matched. See docs/project-velocity/STAGE_V5_HANDOFF.md for physical gates, #0083, #0084 and #0112.
- gotcha: ASGI middleware switches tasks. Measure pool wait from SQLAlchemy session transaction creation, not a caller task attribute.
- V6 at 253b36ba2 passed 144 backend tests, two optional Redis skips, 13 Android host tests. Legacy 400 items used 9 calls vs 407. Hot retry tails varied. See docs/project-velocity/STAGE_V6_HANDOFF.md. #0027 open.
- V7 source 9ef34687c signed ARM64 debug 8482, 22 unchanged libs. OpenJDK 17.0.21 app 311, domain 160, Python 8, Rust 6, 40 unified matched. #0127 Temurin C2, #0128 missing benchmark client, #0084, #0112 and device gates open. docs/project-velocity/STAGE_V7_HANDOFF.md.
- V8 source 897313028 signed ARM64 debug 8494. Final app 487, domain 160, Python 8, Rust 6, unified 40 matched. Worker cancellation, media ownership and cache fixes. #0052, #0056, #0083, #0084, physical #0102, #0112, #0127, #0128 and release gates open. See docs/project-velocity/STAGE_V8_HANDOFF.md.

## Key files
- `app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt`
- `backend/app/api/v1/account_sync.py`
- `app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt`
- `PHASE_5_1_REPORT.md`
- `app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt`
- `app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt`
- `app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt`
- `app/build.gradle.kts`
- `app/src/main/java/eu/kanade/domain/auth/service/AuthManager.kt`
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/account/SettingsAccountScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt`
- `app/src/main/java/eu/kanade/presentation/more/WatchHistoryScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt`

## Open questions
- None logged yet.
