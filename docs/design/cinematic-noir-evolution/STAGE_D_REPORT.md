# Stage D report — Cinematic Library and Schedule

## Status

Engineering implementation complete on Library, Schedule and the anime category screen. Native rendering was verified on the API 37 emulator (x86_64 debug build): the app launched and Library, Schedule and Home were captured. A full interaction matrix (selection mode, bulk actions, scroll restoration, timezone boundaries, large-font layouts) is still a manual acceptance pass. No visual claim below rests on compilation alone.

## Implementation

Stage D applies the Stage B Cinematic Noir v2 foundation to the collection surfaces. Work stayed inside existing routes, screen models and callbacks: no ranking, database, backend, sync, analytics-definition, privacy or navigation contract changed, and no new dependency was added.

### Library

- `LibraryToolbar.kt`: the regular toolbar title uses `CinematicTokens.ScreenHeadingStyle`; the selection toolbar uses the new `selected_count` string with `HeadlineMediumStyle`. Metrics match the previous `headlineMedium.copy(Bold)`, so the toolbar height is unchanged (test `libraryHasOneToolbarHeightAndOneTopInset` still asserts an 88 dp body top / 64 dp bar).
- `AnimeLibraryEmptyState.kt`: the bespoke empty state is now `CinematicEmptyState` (`Your library is empty`, new subtitle, new explore action, `Icons.Outlined.CollectionsBookmark`) centered in the content area. `openLibraryDiscovery` is unchanged.
- `LibraryTabs`, filter/sort controls, category rows, selection actions and progress indicators were left functionally intact; `DestinationHeaderTest` covers their reachability.

### Schedule

- `ScheduleTab.kt`: `ScheduleHeader` is a Column with screen padding, `ScreenHeadingStyle` and two `CinematicFilterChip`s (`All airing`, `In library`). The bespoke `ScheduleFilterSegment` was removed. The chips keep the exact English labels the tests assert via `onNodeWithText`. Week arrows now use localized `Previous week` / `Next week` content descriptions.
- `ScheduleComponents.kt`: date headings use screen padding, a 8 dp gap and `AnimeTitleMediumStyle`; episode titles use `AnimeTitleMediumStyle`; the "in library" marker uses the existing `in_library` string; the empty-day subtitle is the new `schedule_empty_day_subtitle`.
- `ScheduleDayTabs`, section headers, skeletons, episode content and `ScheduleScreenModel` were verified as already compliant and unchanged. Per-date caching, the rolling 7-day window, `shiftWeek`, `selectToday`, `inLibraryOnly`, real countdowns and `YtieScreenContext.SCHEDULE` are untouched.

### Collections (anime category screen)

- `AnimeCategoryScreen.kt`: the empty category state is `CinematicEmptyState` (new title/subtitle, `Icons.Outlined.LibraryBooks`, `Add category` → `onClickCreate`). Shared row and FAB components used by both anime and manga were deliberately not redesigned, so Manga Library surfaces do not change.

### Strings

- `i18n-aniyomi/.../base/strings.xml`: `schedule_all_airing`, `schedule_previous_week`, `schedule_next_week`, `schedule_in_library_empty_title`, `schedule_in_library_empty_subtitle`, `schedule_in_library_show_all`, `schedule_empty_day_subtitle`, `library_empty_subtitle`, `library_empty_action`, `category_empty_title`, `category_empty_subtitle`.
- `i18n/.../base/strings.xml`: `selected_count`.
- Only `base/` is populated; other locales fall back to English, as with earlier new strings.

## Preservation evidence

- `:app:compileDebugKotlin` passes.
- Focused regression run: `DestinationHeaderTest` (13 tests), `HeaderOwnershipWiringTest`, `CompactScheduleTest`, `AnimeLibrarySettingsRedesignTest`, `LibraryProgressPreservationTest`, `ScheduleScreenModelTest` all passed (46 tests in the combined run).
- `SavedLibraryUiTest.continueWatchingKeepsResumeActionAndProgressWithoutHistoryLink` fails, but it also fails on a clean checkout with the Stage D changes stashed (verified), so it is a pre-existing fixture issue, not a Stage D regression.
- No hardcoded categories, anime entries, dates or episode numbers were added; no percentages are fabricated when episode totals are unknown; no countdowns or download actions were invented.

## Native evidence

Captured on `sdk_gphone64_x86_64`, API 37, 1080×2400 at 420 dpi, installed from `app-x86_64-debug.apk`:

- `concepts/captures/stage-d-library.png` — Library tab: Library heading, "0 anime" summary, `All` / `Uncategorized` tabs, filter and sort actions.
- `concepts/captures/stage-d-schedule.png` — Schedule tab: Schedule heading, `All airing` / `In library` chips, week arrows, MON–FRI day strip with the selected day, "Today · Dec 12" section and a partial entry row.
- `concepts/captures/stage-d-home.png` — Home after entering, for comparison with the Stage C captures.

Caveat: the emulator's launcher and System UI raised ANR dialogs during the session; traces point at `nexuslauncher`/`systemui`, not the app, and the app itself rendered each captured screen. This is environment noise, not an app ANR.

## Build artifact

- APK: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (signed debug build, `arm64-v8a`, package `xyz.jmir.tachiyomi.mi.dev`, versionName `0.18.2.1-8351`).
- SHA-256: `02592e4b5b09bb1760e6b0cdebd882354106599c6d92b3f5ed7fd20e3434b9c1`.
- `apksigner verify` passes (Android debug certificate, CN=Android Debug).

## Deviations and accepted trade-offs

- Material Library screens were out of scope; shared components (`CategoryListItem`, `CategoryFloatingActionButton`, `EmptyScreen`) were not restyled.
- Some remaining `MaterialTheme.typography.*` usages in `LibraryTabs`, `CommonEntryItem` and `ScheduleComponents` are accepted because `CinematicTypography` maps those slots to Cinematic tokens.
- Library grid/row layouts were not rewritten; Stage D here is chrome, empty states and Schedule composition. Further grid tuning can be done in a later pass without touching saved state.

## Follow-ups

- Manual acceptance on a physical device: selection mode, bulk actions, scroll restoration, timezone boundary dates, large-font toolbar.
- Capture the empty states (empty library, empty category, in-library-only Schedule) once a fixture or fresh install is available.
