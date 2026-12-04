# projectmem - yakusoku-repo

_Last updated: 2026-12-04_

## Project purpose
**Yakusoku** combines high-performance native streaming, deterministic franchise graph ordering, instant season switching, an intelligent recommendation engine, and a fluid, cinematic Material3 design.

## Recent issues
- [OPEN] #0002 Anime Details episode rows omit downloaded state and download controls [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt] (open)
  - Partial attempt: Show existing downloaded state in episode rows; download enqueue controls remain absent.
- [OPEN] #0001 Partial stream selection memory saves before player initialization and lacks settings [app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt] (open)
  - Partial attempt: Require unique exact server and title match; player success callback and settings remain unfinished.
  - Partial attempt: Added MPV file-loaded confirmation and settings; debug build exposed nullable episode ID compile errors.
  - Partial attempt: Added settings and MPV file-loaded persistence; debug build and 12 selector tests pass, device playback unverified.
- [DONE] #legacy_b07c Legacy issue: fix: support related media in season selection and switching (fixed)
- [DONE] #legacy_b034 Legacy issue: Restore v17 extension support and resolve deferred videos (fixed)
- [DONE] #legacy_1f79 Legacy issue: Fix playback routing for selected anime extensions (fixed)

## Decisions
- Redesign stream selection as grouped radio rows with plain metadata, preserving stream selection and playback logic. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/StreamSelectorDialog.kt]

## Notes
- feat: add authentication diagnostics and error classification
- feat: Extension Hub introduced
- feat: integrate extension hub and enhance source selection and resolution
- ```text test: add unit tests for anime details and extension hub screen models
- feat: add active tracker selection, tabbed anime details UI, and updated onboarding
- feat: integrate Firebase authentication, multi-step onboarding, and account invitation
- feat: integrate Firebase Authentication state and session management
- ```text test: add unit tests for Firebase authentication, session restoration, and feedback sync
- Preserve extension playback failure reasons
- Add pre-playback stream selector with language and quality preferences

## Key files
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchScreenModel.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/home/HomeScreenModelTest.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/PlayerEpisodeDrawer.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchTab.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/search/SearchScreenModelTest.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/search/FranchiseGroupingReliabilityTest.kt`
- `app/src/main/java/eu/kanade/presentation/entries/anime/components/AnimeInfoHeader.kt`
- `app/src/main/java/eu/kanade/presentation/home/HomeComponents.kt`
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsMainScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/main/MainActivity.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/player/loader/EpisodeLoader.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/entries/anime/SeasonSwitchCoordinatorTest.kt`
- `app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModelTest.kt`
- `domain/src/main/java/tachiyomi/domain/entries/anime/model/franchise/SeasonProviderResolver.kt`
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/account/AuthScreen.kt`

## Open questions
- None logged yet.
