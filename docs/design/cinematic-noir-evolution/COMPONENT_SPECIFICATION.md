# Shared component specification

Reuse first. Candidate source exists in `app/src/main/java/eu/kanade/presentation/` and `ui/`; exact implementation selection belongs to Stage B/C after a focused source read. This catalog describes visual contracts, not a mandate to create one class per row.

| Component | Use / structure and dimensions | States, interaction, accessibility and motion |
|---|---|---|
| Primary / secondary / outlined button | One label, optional leading icon; 48 dp min effective height; v2 button radius 14 dp; primary champagne fill, secondary tonal surface, outlined transparent | Enabled/pressed/disabled/loading; keep label and semantics during loading. 90 ms press scale/tone. |
| Icon button / destructive action | 48 dp target, 24 dp icon. Destructive action pairs coral icon with explicit verb in confirmation | Selected/disabled/focused. Label icon-only actions. Confirm destructive operations; 120–180 ms state change. |
| Media poster | 2:3 crop, 10 dp radius; optional title outside image | Loading/error fallback; selected outline; content description includes title, not duplicate visible text. |
| Landscape / Continue Watching | 16:9 image, below-image title + episode/time, 2 dp progress rail | Resume opens existing playback route; progress also has textual value. No text overlays unless image must compact. |
| Editorial card | Large 3:2 or 16:9 art, small kicker, title and concise context | Variants: feature, ranked, taste-backed. Evidence text appears only when present; no fabricated explanation. |
| Episode row | Plain row with title, episode number, runtime/state; progress rail only when partial | Unwatched/watching/watched/selected/disabled. Preserve existing click, long-press, swipe and bulk selection. 180–250 ms optional expansion. |
| Settings / history row | 56–72 dp, title + support line, trailing control/value | Switch, selection, disclosure and destructive variants; minimum 48 dp target; visible focus. |
| Navigation item | 24 dp icon, 12 sp label, 4 dp gap; 64–80 dp bar slot | Selected indicator and semantics; preserve five routes and saved stacks. 180–220 ms crossfade. |
| Filter / preference chip | 12 dp visual radius; 48 dp minimum effective target; 8 dp horizontal gap | Unselected/selected/disabled; selected state has semantic selection and a visible non-color cue. Preference polarity remains explicit in label or grouped control. |
| Metadata label / section header | 12 sp metadata; section uses 20/28 sp with optional action | Plain text first; no badge for decorative metadata. Header action receives a separate target. |
| Metric / chart / timeline | Numeric value plus unit/definition; chart has axis/legend; timeline labels start/end and event meaning | Empty/sparse/loading/error. TalkBack summary communicates values and range; color never carries meaning alone. Do not animate every datum. |
| Search field | `CinematicSearchField`: labeled query, clear action, full-width input | Idle/focused/typing/disabled; clear uses an accessible 48 dp target. Route owns query state and IME action. |
| Bottom sheet / dialog | 24 dp sheet top radius / 20 dp dialog; title, body, content, actions | Drag/back/outside behavior consistent with existing semantics; selected controls keep visible value. Focus stays within modal and restores on close. |
| Skeleton / empty / error | Layout-matched placeholder; concise title/detail/action | No fake data. Reduced motion uses static skeleton. Retry is focusable and actionable. |
| Artwork fallback | Graphite plane, silhouette/emblem and optional title | Stable dimensions; accessible title; no failed-image icon. |

Stage B extends the existing `CinematicComponents.kt` family with `CinematicSearchField`, `CinematicSettingsRow` and `CinematicArtworkFallback`. It reuses `ItemCover`, Coil 3, `HeroArtwork`, and existing episode/player components. See [component migration inventory](COMPONENT_MIGRATION_INVENTORY.md) for later-stage ownership.

Variants to reuse, not duplicate: `LazyLibraryGrid` compact/comfortable layouts, `LibraryTabs`, `AnimeLibraryEmptyState`, `AnimeLibraryLoadingSkeleton`, `PlayerSheet`, `AnimeSourcePicker`, `EpisodeList`, statistics `GroupPanel`/metric/chart helpers, personalization `SettingLabel` and existing source/account dialogs. Artwork transition keys use canonical anime identity; use a finite crossfade when a shared-element scope or loaded image is unavailable. Confirm each contract at implementation before changing. Do not introduce wrappers that only forward identical props.

Motion is interruptible, never required to complete an action. Disable size/crossfade motion when system reduced-motion or animator setting requires it. See [MOTION_SPECIFICATION.md](MOTION_SPECIFICATION.md).
