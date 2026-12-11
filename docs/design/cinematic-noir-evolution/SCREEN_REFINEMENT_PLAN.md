# Screen refinement plan

## Six design anchors

The interactive visual concept package is in [`concepts/index.html`](concepts/index.html). It contains six linked screen concepts; illustrative taste/stat values are labeled. Static design references only.

| Anchor | Refinement contract |
|---|---|
| Home | Wordmark and search entry stay quiet. One non-autoplay hero with title, metadata, synopsis and play/resume. Continue Watching uses landscape cards with exact progress/time. Use an editorial feature for a lead recommendation, compact rows for evidence-backed picks, and distinct poster strips for seasonal/new episode collections. Explanations only cite available signals. Loading keeps hero/row geometry; empty state invites Explore without inventing profile data. |
| Explore + Search | Search remains first and filters remain visible. Explore uses editorial genre tiles and varied collection forms. Search results compact to title, format/status, source/language where known; selected filters persist. Result list scroll and query survive detail/back navigation. Empty, no-network and no-match states name the condition and offer clear/retry. Filter/sort sheet uses native radio/check controls and applied-count summary. |
| Anime Details | Backdrop scrim preserves text contrast. Title and poster are co-present at standard/expanded width; compact uses poster beside title after the first hero. Primary play/resume and library/favorite controls precede episode list. Source switch is a clearly labeled current-source row. Synopsis collapses with explicit expand. Episodes retain watched/partial status and existing sorting/filter/swipe actions. Related and recommendation evidence follow episodes. Shared poster transition requires canonical identity. |
| Video Player | Landscape overlay has title/top actions, centered primary controls, seek rail/time and a bottom strip for audio, subtitles, quality/source, speed and fullscreen. Existing lock and episode navigation remain accessible. Buffering uses a restrained spinner/status; errors retain retry/source-switch paths. Portrait retains transport/seek controls, moves secondary selections into a sheet, and respects system orientation policy. No blur or continuous video overlays. |
| Statistics | Overview leads with recorded active time and a short definition, then two/three key metrics, labeled activity chart and compact breakdown. Seven existing groups remain reachable with drill-down and period state retained. Legends, units, date range, sample/coverage and denominator stay visible. Sparse data uses “not enough recorded data” and avoids fake zeros. Synthetic sample values only appear with illustrative label. |
| Personalization | Taste summary reports only available profile. Separate explicit choices, inferred affinities and discovery preferences through labels and section headings. Profile rows show affinity + confidence with textual evidence count; reveal-gated traits remain hidden until action. Evidence detail separates supporting/contradictory observations and provenance. Keep distinct clear inferred correction, clear explicit choice, confirmed combined feature reset and title feedback. Empty profile states uncertainty, never neutral/dislike. |

## Remaining screens

| Screen | Specification |
|---|---|
| Library | Retain category tabs, compact/comfortable grids, list mode and bulk selection. Grid uses 2:3 artwork, stable keys, progress and status overlays with contrast. Sorting/filtering stays one obvious toolbar entry and preserves state. Compact phone 3 columns at default font; spacious 2 columns; expand adaptively. |
| Schedule | Date strip with selected day/date and timezone label. Group releases chronologically; each plain row shows poster thumb, title, episode and local time/availability. Empty date is explicit; retain existing notification/source actions. |
| Watch History | Anime-level groups, date separators, expandable episode/session rows and a timeline showing recorded interval vs media progress. Search/filter remain visible or one tap away. Export/delete are grouped data actions with existing confirmation and scope. |
| You | One personal overview with concise identity/status then grouped destinations: history, stats, personalization, account, settings, extensions. Avoid repeated cards and duplicate destinations. |
| Account | Identity header, sync state and last known action; restoration progress with category and item totals where already available; privacy controls and separate category selection. Offline/error state says pending/failed without implying loss. |
| Settings | Section headings and plain rows; labels describe effect, current selection appears trailing. Use native switch/radio/list selection. Advanced and destructive actions are visually distinct and confirmed. |
| Extension management | Compact installed/available/update rows, source identity, status, permission/error message and retry. Preserve install/update/uninstall actions and source state. |
| Source selection | Current source explicit, alternatives grouped by availability. Selection acknowledges source change; matching/canonical anime identity preserved. |
| Stream selection | Grouped radio rows with source, resolution, language, codec/size when known; loading and no-match states explain unavailable fields. Preserve variant and remembered-choice semantics. |
| Dialogs / sheets | Same title/action order, safe touch targets, native selection, back behavior. Destructive sheet labels the exact scope. Player sheets are landscape-safe and do not obscure video with expensive effects. |
| Loading / empty / error | Preserve layout geometry. Loading has no false content. Empty has one useful next action. Error provides retry or alternate route and retains user input. |

## Responsive and accessibility targets

Compact phones: one content column, 16 dp inset, horizontal media rails only for related collections. Standard/large phones: 20 dp inset and 2–3 poster columns depending on available width. Landscape phone: compact app bars, content max width 960 dp, two-column Details where useful; player controls centered and inset from cutouts. Tablet/expanded: max 1200 dp, 3–6 poster columns by width, navigation rail, two-column Details and statistics side-by-side panels only when each remains readable. Large fonts reflow to fewer columns and stacked controls. Maintain 48 dp touch targets, safe insets, TalkBack labels/order, keyboard focus and reduced-motion behavior. These are design targets; mocks do not verify native accessibility.
