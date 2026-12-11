# Component migration inventory

Stage B established the shared foundation. Stage C now applies it to Home, Explore, Search and Anime Details while keeping production routes intact.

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
| Adaptive layout | `isMediumWidthWindow`, `isExpandedWidthWindow`, new `recommendedContentMaxWidth` | Apply content bounds and rail behavior in Stage G | Keep five primary destinations and saved navigation stacks |
| Analytics | Existing statistics charts and calculations | Add reusable chart primitives only where current chart code benefits | Never change metric definitions or denominators |

`CinematicDesignSystemShowcase.kt` is preview-only and uses synthetic values. It is not registered as a navigation destination.
