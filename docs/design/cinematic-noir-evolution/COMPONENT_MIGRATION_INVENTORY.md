# Component migration inventory

Stage B established the shared foundation. Stage C applied it to Home, Explore, Search and Anime Details, and Stage D applies it to Library, Schedule and the anime category screen, keeping production routes intact.

| Area | Reuse | Extend | Replace only if needed |
|---|---|---|---|
| Theme and tokens | `CinematicTokens`, `TachiyomiTheme`, `CinematicMotionProvider` | v2 semantic roles, Manrope scale, spacing/shape roles, finite motion defaults | No theme provider or alternate palette family |
| Buttons and state | `CinematicPrimaryButton`, `CinematicSecondaryButton`, `CinematicOutlinedButton`, `CinematicIconButton`, `CinematicTextButton`, `CinematicFilterChip`, `CinematicBadge` | 48 dp minimum action height, selection/status semantics, future destructive variant only when a real call site needs it | No custom per-screen button family |
| Content structure | `CinematicSectionHeader`, `CinematicEmptyState`, `CinematicErrorState`, `CinematicShimmerBox`, `CinematicSettingsRow` | Wrap long section labels and summaries; keep state content callback-driven | Replace local duplicates during their owning stage |
| Search | `SearchInputField`, existing query/filter/recent-search state and callbacks; `CinematicSearchField` remains for simple fields | Keep keyboard actions, clear behavior and filter sheet in the route; quick and active filter targets use 48 dp minimum | Do not replace interaction-specific field with a less capable wrapper |
| Media | `CinematicPosterCard`, `CinematicArtworkFallback`, `HeroArtwork`, Coil 3 loader/cache | Use fallbacks for missing Explore artwork; keep compact Details poster on existing AniList/custom-cover source | No second artwork family or recommendation-specific loader |
| Home and discovery | `AnimeHeroBanner`, `ContinueWatchingRail`, `PickedForYourTasteSection`, `ExploreEditorialFeed`, existing screen models | Continue Watching card opens Details and explicit Resume starts playback; recommendation copy names current ranking context; remove repeated cards for short feeds | Keep recommendation ranking and attribution contracts unchanged |
| Details and sources | `AnimeInfoBox`, `AnimePlayResumeHeroButton`, `AnimeSourcePicker`, existing episode list and screen model | Add compact poster/title composition; raise source row target to 56 dp | Keep source matching, episode reconciliation and playback routing in screen model |
| Episodes and playback | `AnimeEpisodeListItem`, `CinematicEpisodeCard`, existing player panels and MPV controls | Tune visual/accessibility contracts in Stage E while retaining every MPV callback | No playback-control redesign in Stage B |
| Library and collections | `LibraryToolbar`, `LibraryTabs`, `AnimeLibraryEmptyState`, `AnimeCategoryScreen`, existing category/filter/sort/selection state and callbacks | Screen heading typography, `selected_count` string, `CinematicEmptyState` for empty library and empty category with a create action | Keep toolbar height (64 dp bar / 88 dp top inset), categories, filters, selection and progress untouched; shared manga/anime rows and FAB stay as-is |
| Schedule | `ScheduleHeader`, `ScheduleDayTabs`, `ScheduleSectionHeader`, `ScheduleEpisodeContent`, `ScheduleScreenModel` | `CinematicFilterChip` filters (same English labels), tokenized date/episode headings, localized week navigation and empty-day copy | No change to per-date cache, 7-day window, timezone math, countdowns or YTIE instrumentation |
| Adaptive layout | `isMediumWidthWindow`, `isExpandedWidthWindow`, new `recommendedContentMaxWidth` | Apply content bounds and rail behavior in Stage G | Keep five primary destinations and saved navigation stacks |
| Analytics | Existing statistics charts and calculations | Add reusable chart primitives only where current chart code benefits | Never change metric definitions or denominators |

`CinematicDesignSystemShowcase.kt` is preview-only and uses synthetic values. It is not registered as a navigation destination.

## Stage E playback migration

| Interface | Reused components | Stage E change |
|---|---|---|
| HUD and transport | CinematicIconButton, motion tokens, existing player overlay and gestures | Three regions with a dedicated bottom action strip, 56–64 dp primary transport, safe insets and opacity motion. Decorative scrim fades after controls release input. |
| Timeline and feedback | Seeker, thumbnail preview, MPV observer | Isolated timeline updates and single completion. Compact double-tap feedback replaces the animated oval. |
| Selection | PlayerSheet, track rows, StreamSelector, episode drawer, Cinematic buttons | Selected tabs, direct track shortcuts, explicit unknown stream metadata, ready-state radio rows and watched/partial episode labels. |
| Recovery | Existing stream selector callbacks, Cinematic progress and dialog | Resolving Cancel, real buffering/seeking labels and retry/server actions on media failure. |

See [Stage E report](STAGE_E_REPORT.md) and [capability inventory](STAGE_E_CAPABILITY_INVENTORY.md).

## Stage F — Personal Experience (engineering complete; native acceptance open)

| Surface | Reuse and current changes |
|---|---|
| Shared controls | Extended `CinematicFilterChip` with `enabled: Boolean = true`; reused `CinematicSearchField`, `CinematicEmptyState`, `KineticDialog` / `KineticDialogSurface` and `recommendedContentMaxWidth()`. |
| Statistics and seven groups | Preserved existing report models, date filters and export; added `recommendedContentMaxWidth()`, sub-view `"STATISTICS"` overline headers, elevated `OverviewPanel` (`DisplayHeroStyle`, `AnimatedVisibility` formulas), 180 ms one-shot reduced-motion-safe chart reveal, axis/date bounds, actual-date calendar with 48 dp cells and `CalendarIntensityLegend`, hour `00`–`23` heatmap header, 4-swatch `EditionCoverage` legend, `CinematicSearchField` and `48.dp` expandable session rows. |
| Personalization | Preserved TasteFusion profile, scoring, spoiler rules and separate correction/reset operations; applied `recommendedContentMaxWidth()`, 56 dp `PersonalizationLink` and `SettingSwitch` rows, qualitative `statusLabel` mapping, 48 dp `PolarityChip` radio semantics with non-color cues, `CinematicSearchField`, `CinematicEmptyState`, neutral `InferredEmptyState`, 48 dp evidence rows with `stateDescription` and `KineticDialog` confirmations. |
| Watch History | Preserved pagination, grouping, filters, legacy records and deletion; applied `recommendedContentMaxWidth()`, `historyDateLabel` separators, `CinematicSearchField`, `CinematicEmptyState`, `AnimatedVisibility` session details, wrapping `StatRow`, `SessionTimeline` bounds/semantics and `CinematicArtworkFallback`. |
| You, Account, Settings and Privacy | Preserved routes, auth/sync ownership, preference keys and deletion scopes; grouped `MoreScreen` into 3 sections (`VIEWING`, `ACCOUNT & DATA`, `APP`) with 56 dp rows and neutral `"Signed in"` status, added semantic sync status banner (`liveRegion`), authoritative-vs-derived note, 56 dp `JournalSwitch`, `Column` scroll layout in `FirebaseEmailAuthScreen`, destructive `KineticDialog` and 48 dp selective-deletion rows in `YtieBehaviouralDataControls`, and shared typography/inputs in preference widgets. |

The full native acceptance matrix remains open pending physical-device or healthy-emulator verification. See [Stage F report](STAGE_F_REPORT.md) and [Stage F handoff](STAGE_F_HANDOFF.md).

## Stage G — Kinetic Cohesion (engineering complete; native acceptance open)

| Surface | Reuse and current changes |
|---|---|
| Motion & transitions | Aligned `CinematicTokens` durations (`DurationTabMs = 200`, `DurationNavigationMs = 240`, `EasingAccelerate`, tween helpers); removed ordinary-tap haptics in `CinematicMotion.kt`; updated `CinematicTabContent` (200 ms fade + 4 dp slide, 150 ms exit) and `DefaultNavigatorScreenTransition` (240 ms / 150 ms) with `PointerEventPass.Initial` input blocking on inactive/exiting destinations; updated `AdaptiveSheet` to 260 ms and system animator scale awareness. |
| Global navigation & rail | Extended `HomeScreen` rail threshold to `isTabletUi() || isExpandedWidthWindow()`, sharing `TabNavigator` across width changes; refined `YakusokuNavigationBar` (64 dp slots, 4 dp icon-label gap, 24 dp icons, `MetadataStyle` 12 sp labels with `SemiBold`/`Medium` weight, 150 ms indicator/color transitions, `selected`/`stateDescription` semantics); flattened `NavigationRail` with 1 dp `VerticalDivider` and `tonalElevation = 0.dp`. |
| Artwork continuity | Retained `CinematicArtworkTransition` stable-ID crossfade (320 ms, memory-cache/reduced-motion snap) via new `CinematicAsyncArtwork` and `canonicalAnimeTransitionKey` across `AnimeCatalogCard`, `HomeComponents`, `DiscoveryComponents`, `SearchComponents`, `ScheduleComponents`, `WatchHistoryScreen`, `ItemCover` (`AnimeCover`/`Anime`) and `AnimeInfoHeader`. |
| Dialogs, sheets & adaptive layouts | Updated `KineticDialogSurface` (`ShapeDialog` 20 dp + 180 ms entrance), `CinematicModalSheetSurface` (`ShapeSheetV2` 24 dp), `KineticDialog` destructive button (48 dp target + `ErrorContainer`), `CinematicGenreChip` (48 dp clickable target), `ScheduleComponents` dialogs, `MultiSelectListPreferenceWidget`, `TriStateListDialog`, `MainActivity` auth fallback, `SearchFilterSheet`, `AnimeScreen` source sheet, and `recommendedContentMaxWidth()` centering on `HomeTab`, `DiscoveryTab`, `SearchTab`, `ScheduleTab` and `AnimeLibraryContent`. |

See [Stage G report](STAGE_G_REPORT.md) and [Stage G handoff](STAGE_G_HANDOFF.md).

## Stage H acceptance

Home spotlight, side rows and Explore spotlight, grid and ranked rows now use Compose onFirstVisible with active-tab checks. The existing card body and Resume button keep separate actions. No theme, navigation framework, playback UI or layout was replaced. [Historical comparisons and outstanding captures](VISUAL_ACCEPTANCE_REPORT.md) supersede earlier stage status notes. Use the [device workflow](PHYSICAL_DEVICE_ACCEPTANCE.md) for retained C/D layouts and B–G controls.
