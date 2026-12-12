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
