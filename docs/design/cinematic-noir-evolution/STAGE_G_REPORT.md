# Stage G report — Kinetic Cohesion

Stage G engineering is complete. This report records application-wide motion, navigation, adaptive layout, artwork continuity and shared-component consistency refinements, focused automated verification, signed APK details and remaining native acceptance limits. Stage H has not started.

## Changes

- **Motion foundation (`CinematicTokens.kt`, `CinematicMotion.kt`, `CinematicTabContent.kt`, `Navigator.kt`, `AdaptiveSheet.kt`)**:
  - Aligned `DurationTabMs = 200`, `DurationNavigationMs = 240`, added `EasingAccelerate` and shared tween helpers (`selectionFeedbackTween`, `tabEnterTween`, `tabExitTween`, `dialogTween`, `screenEnterTween`, `screenExitTween`).
  - Updated `CinematicTabContent` to a 200 ms fade + 4 dp translation enter / 150 ms fade exit and `DefaultNavigatorScreenTransition` to 240 ms enter / 150 ms exit, resolving immediately under reduced motion.
  - Added `PointerEventPass.Initial` pointer-input consumption on inactive/exiting tabs and screens in `CinematicTabContent` and `ScreenTransition` so exiting destinations cannot intercept input during transitions.
  - Removed default ordinary-tap haptic vibration from `cinematicCardAction` and `cinematicAction` (`hapticFeedback: Boolean = false`), preserving meaningful haptics for long-press selection, slider/seek steps and playback gestures.
  - Updated `AdaptiveSheet` in `presentation-core` to 260 ms settling and system `ANIMATOR_DURATION_SCALE` reduced-motion support.

- **Global navigation & adaptive rail (`HomeScreen.kt`, `NavigationRail.kt`)**:
  - Switched `HomeScreen` to use `NavigationRail` when `isTabletUi() || isExpandedWidthWindow()`, sharing the single `TabNavigator` (`TAB_NAVIGATOR_KEY`) and saved tab state across width changes.
  - Refined `YakusokuNavigationBar` with 64 dp minimum slot height, 4 dp icon-to-label gap (`SpacingTiny`), 24 dp icons, `MetadataStyle` (12 sp) labels with `SemiBold`/`Medium` weight, 150 ms animated indicator width and Champagne/Silver color transitions (reduced-motion safe), `Role.Tab`, `selected` semantics and `stateDescription`.
  - Removed `tonalElevation` shadow from `HomeScreen`'s `NavigationRail` (`tonalElevation = 0.dp` + 1 dp `VerticalDivider`) and aligned `bottomNavVisible` `AnimatedVisibility` to `tabEnterTween` / `tabExitTween`.

- **Stable-ID artwork continuity (`CinematicComponents.kt`, Home, Explore, Search, Library, Schedule, Watch History, Anime Details)**:
  - Retained the approved stable-ID crossfade (`CinematicArtworkTransition`) rather than introducing Compose `sharedElement` across duplicate-card discovery feeds and nested `TabNavigator` → `Navigator` boundaries.
  - Added `canonicalAnimeTransitionKey` and `CinematicAsyncArtwork` (`DurationSharedArtworkMs = 320 ms` crossfade from `CinematicArtworkFallback` using a single Coil `ImageRequest`, snapping immediately on `DataSource.MEMORY_CACHE` hits or reduced motion).
  - Wired `CinematicAsyncArtwork` into `AnimeCatalogCard`, `HomeComponents` (`ContinueWatchingCard`, `PickedForYourTasteSection`, `NewEpisodesSection`), `DiscoveryComponents` (`ExploreEditorialFeed`), `SearchComponents` (`SearchResultRow`), `ScheduleComponents` (`ScheduleEpisodeContent`), `WatchHistoryScreen` (`CoverThumbnail`), `ItemCover` (`AnimeCover` and `Anime` branches, preserving `LocalFeedbackMenu`) and `AnimeInfoHeader` (backdrop and compact/large posters).

- **Dialogs, bottom sheets & cross-screen consistency**:
  - Updated `KineticDialogSurface` to `ShapeDialog` (20 dp) with a 180 ms fade + `0.98f → 1.0f` reduced-motion-safe entrance; updated `CinematicModalSheetSurface` to `ShapeSheetV2` (24 dp top corners); updated `KineticDialog` destructive confirmation with 48 dp minimum target height, `cinematicPressFeedback`, `ErrorContainer` and Coral border differentiation.
  - Added 48 dp minimum target height to clickable `CinematicGenreChip` instances.
  - Migrated `ScheduleDatePickerDialog` and `ScheduleNotificationDialog` (`ScheduleComponents.kt`) to `KineticDialogSurface` and `cinematicSwitchColors()`; migrated `MultiSelectListPreferenceWidget`, `TriStateListDialog` and `MainActivity` account-unavailable fallback to `KineticDialog`; aligned `SearchFilterSheet` and `AnimeScreen` source-picker `ModalBottomSheet` to `ShapeSheetV2` and `CinematicTokens.Scrim`.
  - Applied `recommendedContentMaxWidth()` centering on expanded displays across `HomeTab`, `DiscoveryTab`, `SearchTab`, `ScheduleTab` and `AnimeLibraryContent` (preserving `LibraryToolbar` 64 dp bar / 88 dp top inset).
  - Raised `DiscoveryTab` search bar and filter button to 48 dp, replaced `SubFilterChip` with `CinematicFilterChip`, animated `DiscoveryCategoryChipsRow` selection, expanded `tasteMatches` to 6 columns with `GridGutterExpanded` on wide screens, raised `SearchTab` recent-search items and Clear button to 48 dp, fixed `ScheduleTab` date-transition direction (`targetState >= initialState`), and wired non-network scroll-to-top `onReselect` on `HomeTab` and `ScheduleTab`.

## Cross-screen consistency inventory

| Surface | Stage G changes | Retained implementations | Remaining discrepancies / native checks |
|---|---|---|---|
| Global navigation & rail | Unified `YakusokuNavigationBar` tokens, 64 dp slots, 150 ms selection animation, `NavigationRail` divider & expanded-width trigger | Five primary destinations, `TabNavigator` state preservation, `SearchTab` back-to-Explore, `bottomNavVisible` rule | Verify compact ↔ expanded rail switch and TalkBack tab announcements on device |
| Home | `CinematicAsyncArtwork` on cards/rails, `recommendedContentMaxWidth()` on sections, scroll-to-top `onReselect` | `HeroArtwork` dual-layer composition, Continue Watching details/resume split, recommendation attribution | Verify hero contrast and large-font spotlight height on physical device |
| Explore | 48 dp search/filter triggers, `CinematicFilterChip` sub-filters, 150 ms animated category indicator, 6-col wide grid, `CinematicAsyncArtwork` | `ExploreEditorialFeed` grouping, rank numbering and `onItemDisplayed` impression keys | Verify category switching and genre tiles across compact/expanded/1.6x font scale |
| Search | 48 dp recent-query targets and Clear button, `recommendedContentMaxWidth()`, `CinematicAsyncArtwork` results, `ShapeSheetV2` filter sheet | Query state, recent search persistence, `ActiveFiltersRow` and provider routing | Verify IME search action and filter sheet scrolling in landscape |
| Anime Details | `CinematicAsyncArtwork` on backdrop and compact/large posters, 220 ms synopsis expand/collapse + `stateDescription`, `ShapeSheetV2` source sheet | `AnimeInfoBox` small/large split, `TwoPanelBox`, `EpisodeList`, tracking and source matching | Verify backdrop scrim contrast and two-pane Details on tablet |
| Library | `recommendedContentMaxWidth()` container on `AnimeLibraryContent`, `CinematicAsyncArtwork` on `AnimeCover` in `ItemCover` | `LibraryToolbar` 64 dp / 88 dp top inset, `LibraryTabs`, bulk selection and Manga `ItemCover` path | Pre-existing `SavedLibraryUiTest` fixture failure preserved for Stage H |
| Schedule | Direction-aware `AnimatedContent`, `KineticDialogSurface` dialogs + `cinematicSwitchColors()`, `CinematicAsyncArtwork`, `recommendedContentMaxWidth()` | `ScheduleDayTabs`, 7-day window, timezone math, countdowns and YTIE context | Verify calendar picker and notification dialog on small/landscape screens |
| Watch History, Stats, Personalization, You, Account, Settings | `CinematicAsyncArtwork` in Watch History, `KineticDialog` in `MultiSelectListPreferenceWidget` & `TriStateListDialog`, `MainActivity` auth fallback | Stage F `recommendedContentMaxWidth()`, charts, TasteFusion boundaries, sync/privacy controls | Legacy Manga/Player editor `AlertDialog`s (`ClearDatabaseScreen`, `ChapterSettingsDialog`, `EditorDialogs`, `CustomButtonDialogs`, `PlayerSettingsGesturesScreen`) intentionally left out of Stage G scope |
| Video Player | Preserved untouched (`LocalCinematicReducedMotion` and Stage E controls unaffected) | MPV lifecycle, HUD fade, seeker, stream selector, PiP, lock and YTIE instrumentation | Native MPV playback acceptance carried to Stage H |

## Verification

Focused automated verification ran after the final edit across 29 test classes (`225` tests run, `225` passed, `0` failed, `0` skipped):

- `CinematicMotionInteractionTest` (23/23, including 3 new Stage G tests for inactive-tab pointer blocking, zero ordinary-tap haptics and destructive `KineticDialog` 48 dp target / reduced motion)
- `CinematicSharedComponentsTest` (2/2, including missing-artwork `CinematicAsyncArtwork` fallback test)
- `CinematicTokenContractTest` (2/2)
- `AdaptiveNavigationAndLayoutTest` (4/4 new tests covering bottom-nav 64 dp / `Role.Tab` / `stateDescription`, bottom-nav ↔ rail state preservation and `recommendedContentMaxWidth()`)
- `DestinationHeaderTest` (13/13), `HeaderOwnershipWiringTest` (2/2), `SettingsNavigationTest` (9/9)
- `AnimeActionDisclosureTest` (16/16), `AnimeDetailsTabRegressionTest` (7/7), `AnimeEpisodeListItemTest` (6/6), `EpisodeProgressPresentationTest` (16/16), `EpisodeProgressSyncRestorationTest` (1/1)
- `BrandResourcesTest` (6/6), `ContinueWatchingCardTest` (1/1), `HeroArtworkLayoutTest` (9/9), `HeroArtworkTest` (13/13), `HeroCompositionTest` (8/8), `HomeHeaderTest` (3/3), `StitchHeroInteractionTest` (3/3), `BottomNavVisibilityTest` (1/1)
- `CompactScheduleTest` (9/9), `ScheduleScreenModelTest` (10/10), `DiscoveryScreenModelTest` (14/14), `SearchScreenModelTest` (16/16)
- `AnimeLibrarySettingsRedesignTest` (3/3), `LibraryProgressPreservationTest` (4/4)
- `WatchHistoryGroupingTest` (11/11), `StatisticsPresentationTest` (3/3), `AccountUiTest` (10/10)

Signed ARM64 debug APK:

- Path: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (`96M`)
- Signer: `C=US, O=Android, CN=Android Debug` (certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`)
- APK SHA-256: `e3bfb98edac15b3326744e5c81fea73f1e97036c1f16f2a8c7c1a8820e0a5da4`
- Native verification: Unavailable (`adb devices -l` returned no attached device or booted emulator; emulator recovery skipped per Stage E startup ANR findings). No native motion, rendering or TalkBack acceptance is claimed.

See [Stage G handoff](STAGE_G_HANDOFF.md) and [release issues](RELEASE_ISSUES.md).
