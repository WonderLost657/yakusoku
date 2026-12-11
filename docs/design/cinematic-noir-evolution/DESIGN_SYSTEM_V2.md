# Cinematic Noir Evolution — design system v2

Tokens below are proposed. Keep existing Cinematic Noir roles and map them to the implementation's `CinematicTokens` and Material theme during Stage B. Values are design references in dp/sp, not production code.

## Colour

| Role | Token | Value | Use |
|---|---|---:|---|
| Canvas | Obsidian | `#090B0F` | App background |
| Surface 1 | Graphite | `#14171D` | Grouped controls, selected rows |
| Surface 2 | Elevated graphite | `#1B1F26` | Dialogs, sheets, raised selection |
| Divider / outline | Slate | `#24262B` | Hairlines, low emphasis borders |
| Accent | Champagne | `#D4B475` | Selected state, primary action, focus |
| Accent on | Ink | `#19150D` | Text/icon on champagne fill |
| Primary text | Ivory | `#F4F3EF` | Titles and primary content |
| Secondary text | Silver | `#A5A6AD` | Metadata and support copy |
| Tertiary text | Muted silver | `#777B84` | Disabled and low-priority labels; never essential alone |
| Error | Soft coral | `#FFB4AB` | Error text/icon; pair with label |
| Error surface | Deep oxblood | `#3A2022` | Error grouping |
| Warning | Warm amber | `#E8BE75` | Warning and pending state |
| Success | Soft sage | `#9CC9A7` | Completed and successful sync |
| Scrim | Obsidian 72% | `#090B0F / 72%` | Modal background |
| Artwork scrim | Obsidian 0→86% | vertical | Hero text legibility, darkest at text edge |

Hierarchy stays canvas → surface 1 → surface 2. Do not add shadows to communicate elevation. Use tonal shift and a thin outline. Status colours appear with icon/text; never rely on hue alone. Artwork tint is capped at 12% champagne or 18% sampled hue, whichever is lower. Tint never changes semantic status colors.

Contrast targets: body text ≥4.5:1; large text and meaningful icons ≥3:1; controls and focus boundaries ≥3:1 against adjacent surface. Validate final rendered colors, disabled contrast and artwork overlays in Compose. Do not place essential text on untinted artwork without a measured scrim.

## Typography — Manrope

| Role | Size / line height | Weight | Use |
|---|---|---:|---|
| Display | 34/42 sp | 700 | Hero title only; wraps naturally |
| Page | 28/36 sp | 700 | Screen heading |
| Section | 20/28 sp | 650 | Editorial section heading |
| Content title | 16/24 sp | 650 | Anime, episode and row title |
| Body | 15/22 sp | 400 | Synopsis, description |
| Supporting | 14/20 sp | 400 | Supporting explanation |
| Metadata | 12/18 sp | 500 | Year, studio, status; never sole action label |
| Numeric | 30/36 sp | 700, tabular figures | Primary statistic |
| Button | 14/20 sp | 650 | Action label |
| Overline | 11/16 sp | 650, +0.06em | Rare group marker |

These are baseline sizes. Use platform font scaling; no fixed-height text containers. At ≥1.3 font scale allow multi-line labels, switch tight grids to fewer columns and move metadata below titles. At ≥1.6 scale avoid horizontal chip-only navigation; use wrapping or a list. Respect font weight availability; do not synthesize tiny caps.

## Spacing

Use 4 dp increments: 4, 8, 12, 16, 20, 24, 32, 40, 48, 64. Compact phone horizontal content inset 16 dp; standard/large phone 20 dp; expanded content max width 1200 dp with 24 dp inset. Section gap 32 dp; related subsections 20–24 dp. Row horizontal inset 16 dp, vertical 12–16 dp, minimum row height 56 dp. Chip gap 8 dp; grid gutter 12 dp compact and 16 dp expanded. Bottom navigation label/icon gap 4 dp; destination gap 8 dp. Compact mode may use 16 dp section gaps; never compress touch targets.

## Shape and surfaces

Chips: 12 dp; buttons: 14 dp; poster media: 10 dp; landscape/editorial media: 14 dp; grouped container: 16 dp; bottom sheet top corners: 24 dp; dialog: 20 dp; floating player controls: circular. Avoid cards nested inside cards. Separate plain rows by Slate. Artwork corners may follow crop; do not crop faces to fit a global radius.

## Icons and controls

Use existing Material/icon infrastructure and established icon assets. Optical sizes: 16 dp metadata, 20 dp row action, 24 dp navigation/app bar, 28 dp prominent player control. Consistent 2 dp outline stroke where custom vector is unavoidable. Align icon center to label cap-height. Icon button hit area ≥48×48 dp, control minimum 48×48 dp; player primary target ≥56 dp. Selected state uses champagne icon plus label and a narrow indicator; unselected uses silver. Every icon-only action has a localized TalkBack label and state description.

## Artwork and ambience

| Context | Ratio / crop | Treatment |
|---|---|---|
| Portrait poster | 2:3, `Crop` | Library, compact result, related card |
| Landscape thumbnail | 16:9, `Crop` | Continue Watching; progress is separate 2 dp rail |
| Backdrop | 16:9 source, responsive `Crop` | Hero/details; preserve focal region, dark text-side scrim |
| Editorial feature | 3:2 or 16:9 | Explore collection; title stays outside image when space allows |
| Schedule thumb | 2:3, `Crop` | 44–56 dp width at phone; metadata gets remaining width |
| Player | Source frame | No app blur, recoloring or animated overlay over video |

Use decoded image size near rendered pixel size and reuse the existing image loader/cache. Placeholder: Graphite with a low-contrast emblem/initial and a 2:3 or 16:9 silhouette; failed load preserves layout and title. No shimmer required; if used, one static tonal sweep, disabled under reduced motion. Optional ambient tint may sample a cached low-resolution thumbnail once, bounded as above; skip when unavailable. No real-time blur or continuous extraction.

## State language

Selected = champagne indicator and accessible selected state. Progress = champagne fill with remaining track Slate; show time text. Disabled = secondary text at readable contrast plus disabled semantics. Loading = fixed-size placeholder and optional concise status. Empty = relevant icon/artwork fallback, direct explanation and available next action. Error = named issue plus retry or recovery action. Content availability, sync and recording use labels and icons as well as color.

## Stage B implementation mapping

The palette maps to `CinematicTokens`: `ElevatedGraphite` is `#1B1F26`, `Ink` is `#19150D`, success is sage, warning is amber, and error is coral. `SurfaceContainerHighV2` uses Elevated Graphite; `SurfaceContainerHighestV2` uses Slate. Legacy surface aliases remain stable; new shared components use explicit v2 roles.

Manrope assets provide Regular 400, Medium 500, SemiBold 600 and Bold 700. Requested weight 650 maps to 600. No ExtraBold face is synthesized. Typography uses `sp` scaling and natural wrapping.

Motion defaults: press 90 ms, selection 150 ms, tab 200 ms, expand/collapse 220 ms, bottom sheet 260 ms, dialog 180 ms, screen transition 240 ms, shared artwork 320 ms, player overlay 150 ms and chart appearance 180 ms. These values do not automatically migrate every existing transition.

Review amendments live in [DESIGN_REVIEW.md](DESIGN_REVIEW.md). Stage B delivery and migration scope live in [STAGE_B_REPORT.md](STAGE_B_REPORT.md) and [COMPONENT_MIGRATION_INVENTORY.md](COMPONENT_MIGRATION_INVENTORY.md).
