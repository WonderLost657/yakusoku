# projectmem - yakusoku-repo

_Last updated: 2026-12-13_

## Project purpose
**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

## Recent issues
- [OPEN] #0068 Content preference search has an 18 dp clear target and no explicit field label [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt:1521] (open)
  - Partial attempt: Replaced the custom preference search with CinematicSearchField and its labeled 48 dp clear control; compile pending.
- [OPEN] #0067 Stage F Gradle build terminated with exit 143 during app Kotlin compilation [docs/design/cinematic-noir-evolution/STAGE_F_REPORT.md] (open)
  - Partial attempt: Restarted a single Gradle run with two workers and focused presentation, SQL and sync regressions; build is still running.
  - Failed attempt: Second Gradle build also terminated with exit 143 during :app:compileDebugKotlin. Retrying the compile separately.
- [OPEN] #0066 Statistics expandable metric rows lack 48 dp targets and expanded-state semantics [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt:843] (open)
  - Partial attempt: Expandable metric rows now expose expanded state and a 48 dp minimum target. Verification pending.
- [OPEN] #0065 Personalization segmented preferences lack selected accessibility semantics and can fall below 48 dp [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt:1383] (open)
  - Partial attempt: Preference segments now expose selected radio semantics and have 48 dp minimum height; verification pending.
- [OPEN] #0064 Watch History search clear action has an 18 dp touch target [app/src/main/java/eu/kanade/presentation/more/WatchHistoryScreen.kt:545] (open)
  - Partial attempt: Replaced history search clear icon target with IconButton.
- [OPEN] #0063 Statistics calendar uses 40 dp interactive cells and activity chart divides by zero for all-zero values [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt:680] (open)
  - Partial attempt: Clamp chart scale to at least one and give interactive calendar cells 48 dp with weekday headings and horizontal scrolling.
- [OPEN] #0062 You screen reports Sync enabled for every signed-in account without consulting sync preference or state [app/src/main/java/eu/kanade/presentation/more/MoreScreen.kt:97] (open)
  - Partial attempt: Changed authenticated hub subtitle to Signed in without assuming sync state.
- [OPEN] #0061 YTIE application session recovery regression failed on repeated Stage E run after earlier passes [app/src/test/java/eu/kanade/tachiyomi/data/ytie/YtieEngineAndStorageTest.kt] (open)
  - Partial attempt: The YTIE recovery test passed on the final rerun after one earlier timing failure. No YTIE code was changed.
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
- [OPEN] 5 older open issues, by id: #0036, #0032, #0027, #0022, #0001 (`get_issue(issue_id)` for details)
- [DONE] #0059 Local episode gate regression test passes the gate assertion but expects source text outside the composed lazy viewport [app/src/test/java/eu/kanade/presentation/entries/anime/AnimeDetailsTabRegressionTest.kt:200] (fixed)
- [DONE] #0057 Stage E compile exposed a stale DoubleTapSeekTriangles import after replacing animated gesture feedback [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/GestureHandler.kt] (fixed)
- [DONE] #0055 Stream selector promises remembered playback even when remembrance is disabled or loading fails [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/StreamSelectorDialog.kt] (fixed)
- [DONE] #0054 Player bottom actions compete for width and hide controls on compact screens with skip available [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/PlayerControls.kt] (fixed)
- [DONE] #0053 Episode drawer displays stored milliseconds as seconds in partial progress [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/EpisodeListDialog.kt] (fixed)
- [DONE] #0043 Shared component tests import unavailable Compose assertion helpers [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt:9] (fixed)
- [DONE] #0042 Token contrast unit test calls Android Color methods unavailable in local JVM [app/src/test/java/eu/kanade/presentation/theme/CinematicTokenContractTest.kt:53] (fixed)
- [DONE] #0041 Cinematic tokens mismatch approved v2 status colors, typography scale, spacing and shape roles [app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt] (fixed)
- [DONE] #0040 Your Anime Taste renders indefinite loading after an observed null profile, including after a profile reset. [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt:682] (fixed)
- [DONE] #0039 Phase 5.1 acceptance: global correction clearing removes same-feature explicit polarity; verify intended scope and user-visible behavior [app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt:340] (fixed)
- ...and 36 older fixed issues not shown (`pjm search`, or `get_issue(issue_id)` via MCP)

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
- New feature: feat(home): open anime details from continue watching [app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt]
- New feature: feat(discovery): label explore sections by real recommendation context [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryComponents.kt]
- New feature: feat(details): poster beside title and 56 dp source rows [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt]
- New feature: feat(library,schedule): apply cinematic noir stage D refinements [app/src/main/java/eu/kanade/presentation/category/AnimeCategoryScreen.kt]
- Stage E in progress: player target sizes, settings-menu auto-hide and episode watched state changed; native playback and full acceptance remain pending. [docs/design/cinematic-noir-evolution/STAGE_E_HANDOFF.md]
- New feature: feat(player): improve playback controls and episode status [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/BottomLeftPlayerControls.kt]
- Stage E playback refinement and local source compatibility implemented. API 37 emulator still exhibits Yakusoku startup ANR under load. Native player acceptance and final focused rerun remain open. [docs/design/cinematic-noir-evolution/STAGE_E_REPORT.md]
- Stage E HUD, selector, panels and local source compatibility implemented. Final 54 focused tests pass; an earlier 92-test broad run passed, with a later intermittent YTIE recovery failure. Native playback remains blocked by emulator startup ANR. [docs/design/cinematic-noir-evolution/STAGE_E_REPORT.md]
- Stage F in progress: semantic typography, calendar and preference accessibility, shared search, and accurate account status. Native review is unverified; Stage E ANR and intermittent YTIE recovery remain open. [docs/design/cinematic-noir-evolution/STAGE_F_REPORT.md]
- New feature: feat(stats,personalization): refine statistics, analytics charts and taste UI [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt]

## Key files
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt`
- `backend/app/api/v1/account_sync.py`
- `app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt`
- `PHASE_5_1_REPORT.md`
- `app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt`
- `app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt`
- `app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchScreenModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/App.kt`
- `app/src/main/java/eu/kanade/domain/auth/service/AuthManager.kt`

## Open questions
- None logged yet.
