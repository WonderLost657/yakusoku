# projectmem - yakusoku-repo

_Last updated: 2026-12-10_

## Project purpose
**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

## Recent issues
- [OPEN] #0001 Partial stream selection memory saves before player initialization and lacks settings [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt] (open)
  - Partial attempt: Require unique exact server and title match; player success callback and settings remain unfinished.
  - Partial attempt: Added MPV file-loaded confirmation and settings; debug build exposed nullable episode ID compile errors.
  - Partial attempt: Added settings and MPV file-loaded persistence; debug build and 12 selector tests pass, device playback unverified.
- [DONE] #0013 Anime statistics presents library progress estimate as watched duration and formats seconds as milliseconds [app/src/main/java/eu/kanade/presentation/more/stats/AnimeStatsScreenContent.kt:127] (fixed)
- [DONE] #0012 ViewingDateRangeTest fails to compile with JUnit 4 imports [domain/src/test/java/tachiyomi/domain/viewingintelligence/ViewingDateRangeTest.kt] (fixed)
- [DONE] #0011 Player timeline appends chapter markers twice, including when no synthetic zero marker is needed. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/SeekBar.kt] (fixed)
- [DONE] #0010 Final route and Schedule tests flagged the new Today label and Settings layout assumptions. Review failures against rendered semantics. [app/src/test/java/eu/kanade/presentation/schedule/CompactScheduleTest.kt] (fixed)
- [DONE] #0009 Selected player controls use white on light lavender, below non-text contrast requirements. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/MiddlePlayerControls.kt] (fixed)
- [DONE] #0008 Shared UI compile failed on missing MaterialTheme and dp imports in Schedule, AudioTracksSheet and SubtitleTracksSheet. [app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt:146] (fixed)
- [DONE] #0007 Fresh-install onboarding regression fails after replacing the welcome layout. [app/src/test/java/eu/kanade/tachiyomi/ui/more/YakusokuOnboardingGateTest.kt] (fixed)
- [DONE] #0006 SettingsNavigationTest section inventory assertion fails during overhaul regression run. [app/src/test/java/eu/kanade/presentation/more/settings/screen/account/SettingsNavigationTest.kt] (fixed)
- [DONE] #0005 Library progress regression fixture still passes the removed download filter dependencies to AnimeLibraryScreenModel. [app/src/test/java/eu/kanade/tachiyomi/ui/library/LibraryProgressPreservationTest.kt:59] (fixed)
- [DONE] #0004 Player title always displays SUB, including English dub and unclassified streams. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/TopLeftPlayerControls.kt] (fixed)
- ...and 5 older fixed issues not shown (`pjm search`, or `get_issue(issue_id)` via MCP)

## Decisions
- Redesign stream selection as grouped radio rows with plain metadata, preserving stream selection and playback logic. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/StreamSelectorDialog.kt]
- Retain Midnight Sakura semantic roles. Use artwork for Home and Anime Details, and flat content-first rows for search, schedule, setup and utility screens. Keep routing and authorization on existing services.

## Notes
- New feature: feat(ytie): add centralized behavioural engine, instrumentation, and privacy controls [app/src/main/java/eu/kanade/domain/DomainModule.kt]
- New feature: feat(behavioursense): add domain evidence contracts, analyzers, scoring, and evaluation suite [domain/src/main/java/tachiyomi/domain/behavioursense/model/BehaviouralInterpretations.kt]
- New feature: feat(behavioursense): add versioned SQLDelight storage, coupled deletions, and batched YTIE flush [data/src/main/java/tachiyomi/data/behavioursense/BehaviourSenseRepositoryImpl.kt]
- New feature: feat(tasterank): add production coordinator, cache, prefs and attribution plumbing [app/src/main/java/eu/kanade/domain/DomainModule.kt]
- New feature: feat(tasterank): route Home and Explore recommendations through coordinator [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt]
- New feature: feat(ytie): paged playback sessions and per-session deletion [app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt]
- New feature: feat(tasterank): make MMR diversity lambda a real preference [app/src/main/java/eu/kanade/domain/recommendation/service/RecommendationPreferences.kt]
- New feature: feat(settings): dedicated personalization settings screen [app/src/main/java/eu/kanade/presentation/more/MoreScreen.kt]
- New feature: feat(history): session-based watch history grouped by anime [app/src/main/java/eu/kanade/presentation/more/WatchHistoryScreen.kt]
- gotcha: Episode totalSeconds and lastSecondSeen are stored in milliseconds by PlayerViewModel despite their names. [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt:1857]

## Key files
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModelTest.kt`
- `app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/home/HomeScreenModelTest.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/PlayerEpisodeDrawer.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/search/SearchScreenModelTest.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchTab.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/search/FranchiseGroupingReliabilityTest.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsMainScreen.kt`
- `app/src/test/java/eu/kanade/presentation/more/settings/screen/account/SettingsNavigationTest.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/library/LibraryProgressPreservationTest.kt`

## Open questions
- None logged yet.
