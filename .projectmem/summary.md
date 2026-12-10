# projectmem - yakusoku-repo

_Last updated: 2026-12-10_

## Project purpose
**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

## Recent issues
- [OPEN] #0001 Partial stream selection memory saves before player initialization and lacks settings [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt] (open)
  - Partial attempt: Require unique exact server and title match; player success callback and settings remain unfinished.
  - Partial attempt: Added MPV file-loaded confirmation and settings; debug build exposed nullable episode ID compile errors.
  - Partial attempt: Added settings and MPV file-loaded persistence; debug build and 12 selector tests pass, device playback unverified.
- [DONE] #0019 Viewing patterns crashes on native calendar rendering when leading week cells look up null in TreeMap [app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt:568] (fixed)
- [DONE] #0018 Disposable Android 35 emulator shows System UI and launcher ANRs, followed by Yakusoku first-launch ANR after upgrade [PHASE_3_REPORT.md] (fixed)
- [DONE] #0017 Combined Phase 3 app regression and package run terminated with exit 143 after Kotlin compilation [app/build.gradle.kts] (fixed)
- [DONE] #0016 100k session activity query takes 16s warm because each minute-group page sorts the remaining history [data/src/main/sqldelightanime/dataanime/viewing_intelligence.sq:23] (fixed)
- [DONE] #0015 Phase 3 compile saw repository edits before SQLDelight and domain artifacts were regenerated [data/src/main/java/tachiyomi/data/contentsense/ContentSenseRepositoryImpl.kt:211] (fixed)
- [DONE] #0014 Phase 3 regression run reproduced AniList playback test failure: TrackerManager.activeTracker() has no MockK answer [app/src/test/java/eu/kanade/tachiyomi/data/track/anilist/AnilistPlaybackTrackingTest.kt] (fixed)
- [DONE] #0013 Anime statistics presents library progress estimate as watched duration and formats seconds as milliseconds [app/src/main/java/eu/kanade/presentation/more/stats/AnimeStatsScreenContent.kt:127] (fixed)
- [DONE] #0012 ViewingDateRangeTest fails to compile with JUnit 4 imports [domain/src/test/java/tachiyomi/domain/viewingintelligence/ViewingDateRangeTest.kt] (fixed)
- [DONE] #0011 Player timeline appends chapter markers twice, including when no synthetic zero marker is needed. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/SeekBar.kt] (fixed)
- [DONE] #0010 Final route and Schedule tests flagged the new Today label and Settings layout assumptions. Review failures against rendered semantics. [app/src/test/java/eu/kanade/presentation/schedule/CompactScheduleTest.kt] (fixed)
- ...and 11 older fixed issues not shown (`pjm search`, or `get_issue(issue_id)` via MCP)

## Decisions
- Redesign stream selection as grouped radio rows with plain metadata, preserving stream selection and playback logic. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/StreamSelectorDialog.kt]
- Retain Midnight Sakura semantic roles. Use artwork for Home and Anime Details, and flat content-first rows for search, schedule, setup and utility screens. Keep routing and authorization on existing services.
- Viewing Intelligence reads existing YTIE tables. Date-filtered historical durations cover fully contained sessions; activity buckets count starts, since stored watched intervals lack UTC endpoints. [PHASE_3_HANDOFF.md]

## Notes
- New feature: feat(behavioursense): add versioned SQLDelight storage, coupled deletions, and batched YTIE flush [data/src/main/java/tachiyomi/data/behavioursense/BehaviourSenseRepositoryImpl.kt]
- New feature: feat(tasterank): add production coordinator, cache, prefs and attribution plumbing [app/src/main/java/eu/kanade/domain/DomainModule.kt]
- New feature: feat(tasterank): route Home and Explore recommendations through coordinator [app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt]
- New feature: feat(ytie): paged playback sessions and per-session deletion [app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt]
- New feature: feat(tasterank): make MMR diversity lambda a real preference [app/src/main/java/eu/kanade/domain/recommendation/service/RecommendationPreferences.kt]
- New feature: feat(settings): dedicated personalization settings screen [app/src/main/java/eu/kanade/presentation/more/MoreScreen.kt]
- New feature: feat(history): session-based watch history grouped by anime [app/src/main/java/eu/kanade/presentation/more/WatchHistoryScreen.kt]
- gotcha: Episode totalSeconds and lastSecondSeen are stored in milliseconds by PlayerViewModel despite their names. [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt:1857]
- New feature: feat(analytics): add native viewing intelligence [app/src/main/java/eu/kanade/presentation/more/MoreScreen.kt]
- New feature: feat(analytics): selectable content measures and title interactions [app/src/main/java/eu/kanade/tachiyomi/data/viewing/ViewingIntelligence.kt]

## Key files
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/ytie/YtieBehaviouralEngine.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/stats/ViewingIntelligenceContent.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/home/HomeScreenModelTest.kt`
- `app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModelTest.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/PlayerEpisodeDrawer.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/search/FranchiseGroupingReliabilityTest.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/search/SearchScreenModelTest.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreenModel.kt`
- `app/src/test/java/eu/kanade/presentation/more/settings/screen/account/SettingsNavigationTest.kt`

## Open questions
- None logged yet.
