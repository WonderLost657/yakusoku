# projectmem - yakusoku-repo

_Last updated: 2026-12-14_

## Project purpose
**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

## Recent issues
- [OPEN] #0086 Post-RC Patch 01: Adaptive preferred source selection and YTIE episode sourceId attribution (repaired locally in 14adb88b2; device check open)
  - Partial attempt: Added `sourceIdOverride` to `contentRefForEpisode`, indexed `MEDIA_LOADED` `DISTINCT playback_session_id` query, `AdaptiveSourceSelector`, non-blocking `AnimeScreenModel` integration, and Personalization toggle; SQLite and unit/UI suites pass.
- [OPEN] #0085 Post-RC Patch 01: Firebase cold-start profile barrier reset, Google Sign-In fallback, and Firebase AccountEditor actions (repaired locally in 2d695059f; device and production rollout open)
  - Partial attempt: Fixed cached Firebase principal verification in `LocalProfileGate`, `AuthStateListener` cold-null guard, `GetSignInWithGoogleOption` fallback, Firebase profile/password editing, and `AccountEditor` gating; auth and Compose tests pass, `api.yakusoku.app` rollout still pending.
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
- [OPEN] #0022 Installation-wide databases and preferences expose prior account data after account switches [app/src/main/java/eu/kanade/tachiyomi/di/AppModule.kt:88] (open)
  - Partial attempt: Added durable profile-slot registry and synthetic transition tests; integration and verification remain.
  - Partial attempt: Bound SQLDelight and profile preferences to frozen local slot; auth metadata and encrypted token store remain device-scoped. UI/auth transitions are not wired.
  - Partial attempt: Added process-frozen scoped storage, auth transition barrier, profile choice, and feedback scope gates; Android compilation and full lifecycle verification remain.
- [OPEN] #0001 Partial stream selection memory saves before player initialization and lacks settings [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt] (open)
  - Partial attempt: Require unique exact server and title match; player success callback and settings remain unfinished.
  - Partial attempt: Added MPV file-loaded confirmation and settings; debug build exposed nullable episode ID compile errors.
  - Partial attempt: Added settings and MPV file-loaded persistence; debug build and 12 selector tests pass, device playback unverified.
- [DONE] #0082 AuthManager logs Firebase user IDs and restoration error messages. Remove identity details from diagnostics. (fixed)
- [DONE] #0081 AccountManagerTest late profile response cannot resurrect signed out account failed during full suite (fixed)
- [DONE] #0080 Full Android suite failed BehaviourSenseIntegrationAndBenchmarkTest historical migration fixture (fixed)
- [DONE] #0079 FastAPI validation handler echoes rejected input and raw validator context, including private fields. (fixed)
- [DONE] #0078 CacheService logs the full Redis connection URL, which can include credentials. (fixed)
- [DONE] #0077 Public FastAPI health probe returns raw database exception strings to unauthenticated clients. (fixed)
- [DONE] #0076 Production Settings accepts development JWT signing default when JWT_SECRET_KEY is omitted (fixed)
- [DONE] #0075 Second PostgreSQL suite failed feedback RPC after public metadata creation by legacy sync tests. Isolate databases. (fixed)
- [DONE] #0074 Baseline coalesced checkpoints and selective delete failed in YtieEngineAndStorageTest (fixed)
- [DONE] #0073 Explore editorial impressions use composition effects. Check viewport and inactive navigation before attribution. (fixed)
- ...and 58 older fixed issues not shown (`pjm search`, or `get_issue(issue_id)` via MCP)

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

## Notes
- New feature: feat(player): improve playback controls and episode status [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/BottomLeftPlayerControls.kt]
- Stage E playback refinement and local source compatibility implemented. API 37 emulator still exhibits Yakusoku startup ANR under load. Native player acceptance and final focused rerun remain open. [docs/design/cinematic-noir-evolution/STAGE_E_REPORT.md]
- Stage E HUD, selector, panels and local source compatibility implemented. Final 54 focused tests pass; an earlier 92-test broad run passed, with a later intermittent YTIE recovery failure. Native playback remains blocked by emulator startup ANR. [docs/design/cinematic-noir-evolution/STAGE_E_REPORT.md]
- Stage F in progress: semantic typography, calendar and preference accessibility, shared search, and accurate account status. Native review is unverified; Stage E ANR and intermittent YTIE recovery remain open. [docs/design/cinematic-noir-evolution/STAGE_F_REPORT.md]
- New feature: feat(stats,personalization): refine statistics, analytics charts and taste UI [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt]
- New feature: feat(history,account,settings): refine watch history, you hub, account sync and privacy [app/src/main/java/eu/kanade/presentation/more/MoreScreen.kt]
- Stage F engineering complete: Statistics (7 groups), Personalization, Watch History, You, Account/Sync, Settings and Privacy refined under Cinematic Noir v2. 120/121 focused unit tests pass (1 pre-existing TasteFusion migration 143->144 fixture failure); signed ARM64 debug APK SHA-256...
- New feature: feat(motion,nav): align Stage G motion timings, navigation bar, rail and pointer blocking [app/src/main/java/eu/kanade/presentation/theme/CinematicMotion.kt]
- New feature: feat(ui): wire stable-ID artwork continuity, dialog consistency and adaptive widths [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt]
- Stage H debug APK 1cb72b0f9 verified. Domain 272/272, source API 57/57, backend 140/140. App 1126/1131, 2 live skips, 2 fixes verified, timing #0083 unresolved. See STAGE_H_HANDOFF.md. ANR, D8, native MPV, visuals and hosted two-device replay remain open.
- Post-RC Patch 01 APK `0.18.2.1-8372` (`14adb88b2`, SHA-256 `f8c26c9f...8fb`) verified locally: `:domain` + 15 targeted `:app` suites 387/387 pass; backend 123 passed / 17 skipped; Firebase cold-start/sign-in/editor repaired locally (`2d695059f`); Adaptive Source Selection + YTIE `sourceIdOverride` + setting implemented (`14adb88b2`). See [PATCH_01_REPORT.md](PATCH_01_REPORT.md). Device confirmation and prod rollout remain open.

## Key files
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt`
- `app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt`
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
- `app/src/main/java/eu/kanade/domain/auth/service/AuthManager.kt`
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/account/SettingsAccountScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt`
- `app/src/main/java/eu/kanade/presentation/more/WatchHistoryScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchScreenModel.kt`

## Open questions
- None logged yet.
