# Component migration inventory

Stage B establishes foundations and keeps production routes intact. Later stages reuse the shared implementations below.

| Area | Reuse | Extend | Replace only if needed |
|---|---|---|---|
| Theme and tokens | `CinematicTokens`, `TachiyomiTheme`, `CinematicMotionProvider` | v2 semantic roles, Manrope scale, spacing/shape roles, finite motion defaults | No theme provider or alternate palette family |
| Buttons and state | `CinematicPrimaryButton`, `CinematicSecondaryButton`, `CinematicOutlinedButton`, `CinematicIconButton`, `CinematicTextButton`, `CinematicFilterChip`, `CinematicBadge` | 48 dp minimum action height, selection/status semantics, future destructive variant only when a real call site needs it | No custom per-screen button family |
| Content structure | `CinematicSectionHeader`, `CinematicEmptyState`, `CinematicErrorState`, `CinematicShimmerBox`, `CinematicSettingsRow` | Wrap long section labels and summaries; keep state content callback-driven | Replace local duplicates during their owning stage |
| Search | Existing route search state and filter callbacks; new `CinematicSearchField` | Adopt field in Stage C or F where current interaction matches; keep clear callback wired to the route's query state | No direct Stage B route migration |
| Media | `ItemCover`, `CinematicPosterCard`, `CinematicEpisodeCard`, `CinematicLandscapeCard`, `HeroArtwork`, Coil 3 loader/cache | Use v2 fallback, shape and scrim roles; maintain canonical IDs and rendered-size decoding | Replace bespoke artwork only when it duplicates these contracts |
| Episodes and playback | `AnimeEpisodeListItem`, `CinematicEpisodeCard`, existing player panels and MPV controls | Tune visual/accessibility contracts in Stage E while retaining every MPV callback | No playback-control redesign in Stage B |
| Adaptive layout | `isMediumWidthWindow`, `isExpandedWidthWindow`, new `recommendedContentMaxWidth` | Apply content bounds and rail behavior in Stage G | Keep five primary destinations and saved navigation stacks |
| Analytics | Existing statistics charts and calculations | Add reusable chart primitives only where current chart code benefits | Never change metric definitions or denominators |

`CinematicDesignSystemShowcase.kt` is preview-only and uses synthetic values. It is not registered as a navigation destination.
