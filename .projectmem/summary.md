# projectmem - yakusoku-repo

_Last updated: 2026-12-12_

## Project purpose
**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

## Recent issues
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
- [DONE] #0043 Shared component tests import unavailable Compose assertion helpers [app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt:9] (fixed)
- [DONE] #0042 Token contrast unit test calls Android Color methods unavailable in local JVM [app/src/test/java/eu/kanade/presentation/theme/CinematicTokenContractTest.kt:53] (fixed)
- [DONE] #0041 Cinematic tokens mismatch approved v2 status colors, typography scale, spacing and shape roles [app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt] (fixed)
- [DONE] #0040 Your Anime Taste renders indefinite loading after an observed null profile, including after a profile reset. [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt:682] (fixed)
- [DONE] #0039 Phase 5.1 acceptance: global correction clearing removes same-feature explicit polarity; verify intended scope and user-visible behavior [app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt:340] (fixed)
- [DONE] #0038 Advanced personalization resets inferred profile immediately without confirmation [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt] (fixed)
- [DONE] #0037 Inferred preference Clear action does not clear confirmation or rejection watermarks [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt:985] (fixed)
- [DONE] #0035 Statistics overview chart gives unequal date gaps equal spacing and calendar rows do not align to weekdays [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt:530] (fixed)
- [DONE] #0034 Phase 5.1 x86_64 emulator app launch reports ANR after cold boot; native visual verification blocked pending retry [PHASE_5_1_REPORT.md] (fixed)
- [DONE] #0033 Source selection confirmation remains visible after switching sources [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt:1419] (fixed)
- ...and 31 older fixed issues not shown (`pjm search`, or `get_issue(issue_id)` via MCP)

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
- Stage D applies Cinematic Noir v2 to Library, Schedule and the anime category screen as chrome, empty states and Schedule composition only, keeping every category, filter, selection, progress, timezone and instrumentation contract; no grid/row layout rewrite. [docs/design/cinematic-noir-evolution/STAGE_D_REPORT.md]

## Notes
- Phase 5.1 is in progress: personalization navigation and statistics overview were refactored; full parity and native visual review remain pending. [PHASE_5_1_REPORT.md]
- gotcha: TasteFusion merges active title-specific INFERRED_PREFERENCE_INCORRECT corrections into feature-wide rejection watermarks during rebuild; clearing a global rejection cannot override a separate active title-specific rejection. [domain/src/main/java/tachiyomi/domain/tastefusion/service/TasteFusionEngine.kt]
- Phase 5.1 continuation: 43 focused tests pass and emulator screenshots cover statistics, habits, content editor, advanced settings and empty taste; populated evidence and full parity remain unverified. [PHASE_5_1_REPORT.md]
- New feature: feat: refine statistics navigation and taste inspection [app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt]
- Phase 5.1 acceptance remains open: offline wiped Android 37 emulator cold launches took 17.1s and 22.4s; third timed out, Google Play Services ANRs observed, app cause unconfirmed. [PHASE_5_1_REPORT.md]
- Phase 5.1 focused SQL-backed regression passes: clearing global rejection preserves unrelated explicit preference and active same-feature title rejection watermark; restart, UI and sync remain unverified. [app/src/test/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionIntegrationAndBenchmarkTest.kt]
- Phase 5.1 closure completes targeted engineering, SQL regression, source parity and signed APK. Retained emulator host logs lack a Yakusoku ANR trace and no device was attached. Original startup ANR remains open for physical-device trace. [PHASE_5_1_REPORT.md]
- New feature: feat(home): open anime details from continue watching [app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt]
- New feature: feat(discovery): label explore sections by real recommendation context [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryComponents.kt]
- New feature: feat(details): poster beside title and 56 dp source rows [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt]
- Stage D verification: `:app:compileDebugKotlin` passes; DestinationHeader, HeaderOwnershipWiring, CompactSchedule, AnimeLibrarySettingsRedesign, LibraryProgressPreservation and ScheduleScreenModel tests pass; ARM64 debug APK signed with SHA-256 `02592e4b5b09bb1760e6b0cdebd882354106599c6d92b3f5ed7fd20e3434b9c1`. `SavedLibraryUiTest.continueWatchingKeepsResumeActionAndProgressWithoutHistoryLink` fails on a clean tree too, so it is a pre-existing fixture issue. Native Library and Schedule captures were taken on the API 37 emulator; a full interaction matrix is still manual. [docs/design/cinematic-noir-evolution/STAGE_D_REPORT.md]
- gotcha: the emulator launcher and System UI raised ANR dialogs during Stage D captures; traces point at `nexuslauncher`/`systemui`, not Yakusoku. Do not treat emulator startup instability as an app ANR without an app trace.

## Key files
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt`
- `app/src/main/java/eu/kanade/presentation/more/PersonalizationSettingsScreen.kt`
- `backend/app/api/v1/account_sync.py`
- `app/src/test/java/eu/kanade/presentation/theme/CinematicSharedComponentsTest.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt`
- `PHASE_5_1_REPORT.md`
- `app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/tastefusion/TasteFusionPipeline.kt`
- `app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt`
- `app/src/main/java/eu/kanade/presentation/library/components/LibraryToolbar.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/schedule/ScheduleTab.kt`
- `app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt`
- `app/src/main/java/eu/kanade/presentation/category/AnimeCategoryScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchScreenModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt`
- `app/src/main/java/eu/kanade/domain/auth/service/AuthManager.kt`
- `app/src/main/java/eu/kanade/tachiyomi/App.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt`

## Open questions
- None logged yet.
