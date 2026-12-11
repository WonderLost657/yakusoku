# Visual audit — Stage A

## Baseline and evidence

Baseline: clean worktree at `06c3648cd8c631346fef17714c881a4f7d466ad1` (2026-12-11). Reviewed approved Stitch finals in `design/stitch-final/screenshots/`, the Phase 5.1 captures in `docs/ytie/phase-5-1/`, current Compose source and `PHASE_5_1_PARITY.md`. The repository has no verified capture of every current screen. Stitch is an approved design reference, not proof of current production rendering. Phase 5.1 images are native captures; all are narrow portrait layouts. No emulator run was needed.

Observed capture facts: Home has a clear cinematic hero and Continue Watching, then shifts into a two-column/repeated-card recommendation region; the long page has distinct new-episode rows and five-destination navigation. Explore has visible season filters, an image feature, genres, personalized recommendations and ranking. Anime Details puts artwork, title, actions, source and episodes in one long scroll; its hero consumes substantial initial viewport height. The Phase 5.1 Statistics screen shows measured-time definition, summary values, chart, calendar and content breakdown in a largely text-and-row presentation. Personalization overview uses flat grouped rows and a taste summary; it differentiates watching, explicit content, discovery and privacy destinations. These observations come from named captures, not a claim that every current device matches them.

Source inspection confirms adaptive small/large Anime Details implementations; source switching, episode selection/progress, related content, tracking and callbacks already exist. Statistics stores group/date/search/filter/export state and routes seven groups. Personalization exposes separate inferred correction, explicit polarity and title feedback actions. Phase 5.1 source parity is complete; native interaction, populated taste evidence, broad adaptive/accessibility review and physical-device acceptance remain pending. The recorded startup ANR has no Yakusoku trace and remains unconfirmed.

## Screen-by-screen assessment

Ratings assess refinement opportunity, not failure severity. **Moderate** means targeted polish can improve a screen; **substantial** means composition needs a broader visual pass while behavior remains intact.

| Screen | Level | Evidence-based observation and refinement target |
|---|---|---|
| Home | Moderate | Approved capture establishes strong artwork-led identity and clear primary resume action. Recommendation regions vary in card shape, but title/metadata hierarchy and surface rhythm can be more intentional. Preserve contexts; distinguish editorial, taste-based and episode collections. |
| Explore | Moderate | Approved capture contains real editorial structure and genre tiles. Search, seasonal filters and collections compete for first attention. Establish search-first entry and a calmer hierarchy. |
| Search | Moderate | Approved `04-search-active`, `04-search-results` and `05-search-states` cover active/results/empty states. Align result density, query/filter state and sort/filter controls; no claim of broken behavior. |
| Anime Details | Moderate | Capture shows backdrop, title, resume, actions, source and episode list. Hero takes substantial initial height. Keep primary episode controls closer while preserving artwork and actions. |
| Library | Minor | Approved normal and bulk captures establish grid/list and selection. Refine category/filter hierarchy and grid density; preserve bulk actions and progress. |
| Schedule | Minor | Approved capture includes schedule presentation. Improve date-to-release grouping and timezone clarity without altering timing semantics. |
| Video Player | Moderate | Approved landscape concept covers controls; portrait state capture exists. Keep overlay hierarchy legible and controls reachable; avoid video-time effects. |
| Stream Selector | Minor | Approved ready/error screens represent variant matching and error state. Clarify selected stream metadata and retain all source-match details. |
| Source Selector | Minor | Approved source selection exists. Make current source and switch outcome obvious; preserve source identity/matching. |
| Extension management | Minor | Approved hub exists. Clarify installed/available/update/error states with compact rows. |
| Statistics: overview | Moderate | Native capture exposes measured time and definitions; numeric hierarchy and chart legend can improve. Keep definitions and filters. |
| Statistics: habits/activity | Moderate | Existing group covers date-bounded activity and calendar. Improve scale, labels and sparse periods, not metric meaning. |
| Statistics: anime/episodes | Moderate | Drill-down and session evidence are present in parity inventory. Make nested title → episode → session hierarchy legible. |
| Statistics: content breakdown | Moderate | Current capture has denominator/coverage copy and overlapping genres. Improve compact comparison and explanation placement. |
| Statistics: taste | Minor | Uses existing TasteFusion profile and snapshots. Keep the link to Personalization and show evidence availability. |
| Statistics: playback experience | Minor | Existing source/language/quality and reliability groups. Clarify sample gates and source outcome labels. |
| Statistics: recommendations | Minor | Existing exposure and outcome measures. Make attribution and sample maturity explicit. |
| Statistics: advanced diagnostics | Minor | Existing health and learned-ranking diagnostics. Keep technical density behind a clear advanced destination. |
| Personalization overview | Moderate | Native capture has clear flat destination groups. Refine summary and state markers while retaining section separation. |
| Content preference editors | Moderate | Taxonomy supports eight dimensions, search, selected-only and three explicit polarities. Improve chip/row scanning without making trait meaning ambiguous. |
| Inferred taste profile | Moderate | Empty state captured; populated profile not verified natively. Distinguish inferred affinity, confidence and contradiction visually. |
| Preference evidence details | Moderate | Source model includes independent support, confidence, evidence and spoiler reveal. Use progressive disclosure; do not leak spoiler-sensitive labels before reveal. |
| Watch History | Moderate | Grouping, filters, paging, session evidence and deletion have source/test coverage. Timeline and record nesting need clear visual levels. |
| You | Moderate | Approved hub groups destinations. Reduce repeated card framing and make destination order scan quickly. |
| Account and sync | Minor | Approved account/sync capture exists. Status, restore progress, privacy scope and offline/error states need consistent hierarchy. |
| Settings | Minor | Approved settings capture exists. Group rows, native selection feedback and destructive action clarity. |
| Dialogs and sheets | Minor | Approved overlay/player-sheet references exist. Align title, selection, loading and destructive variants. |
| Loading / empty / error | Moderate | Captures cover empty taste, search, stream selector and player errors. Reuse a consistent status grammar and actionable retry. |
| Navigation | Minor | Five destinations are explicit in approved captures and source. Retain selected-tab visibility and state restoration; adaptive rail on expanded windows. |
| Launch | Minor | No trustworthy startup visual/performance audit exists. Preserve current launch path; do not add design-time initialization or claim startup fix. |

## Cross-screen findings

- The identity is already recognizable: near-black canvas, warm restrained accent, Manrope-like sans typography, anime artwork and five destinations.
- Existing Stitch material is broad and useful. This stage evolves hierarchy, consistency and adaptive behavior rather than replacing the visual language.
- Capture evidence is portrait-heavy. Landscape player is a separate concept. Tablet, large-font and real device contrast/focus behavior remain design targets, not verified outcomes.
- Use one screen surface and separators for most dense content. Reserve filled surfaces for selected state, grouped controls and media artwork.
- The prototype in `concepts/` is a design-only exploration with illustrative synthetic statistics and taste evidence. It does not represent production data or final Compose behavior.
