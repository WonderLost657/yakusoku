# Yakusoku — Cinematic Noir Design System (`DESIGN.md`)

- **Stitch Project**: Yakusoku — Design Exploration (`871081121855311648`)
- **Project URL**: https://stitch.google.com/projects/871081121855311648
- **Authoritative Design System ID**: `dd216b4510d9432499bdf3e87ecef9d1`
- **Approved Anchor Screen**: `01 - Home` (`43b7ee2652b04954b238eb7a44a63b2d`)
- **Platform Target**: Native Android (Jetpack Compose / Material3 tokens), `390 × 844` dp portrait and `844 × 390` dp landscape player

---

## 1. Visual Identity & Core Philosophy

**Cinematic Noir** synthesizes compact full-bleed theatrical framing, near-black obsidian luxury, and Japanese editorial hairline precision. The UI steps back so 2D anime artwork, story copy, and episode continuity remain dominant.

- **Streaming-Only Scope**: Zero episode download controls, queues, download filters, ads, subscription paywalls, or manga interfaces.
- **Artwork Discipline**: Authentic 2D cel-shaded anime key art and episode stills only; zero decorative corner pills, rating badges, or text watermarks overlaid on imagery.
- **No Unnecessary Chrome**: Minimal shadows, zero glassmorphism blurs, zero nested card cages, sentence-case labels throughout, and at most one dominant primary action per section.

---

## 2. Color Tokens

| Role | Hex | Usage | Contrast Notes |
| --- | --- | --- | --- |
| Canvas | `#090B0F` | Page backgrounds, bottom navigation bar, lower hero fade | Deepest obsidian layer |
| Surface | `#14171D` | List containers, modal sheets, dialogs, search inputs, player sheets | Clean tonal step above Canvas |
| Surface Elevated | `#1E2024` | Active input focus, skeleton shimmer bars | Subtle luminance lift |
| Divider | `#24262B` | `1dp` structural hairlines, progress tracks, quiet outlines | Low-glare boundary without shadows |
| Accent (Champagne Gold) | `#D4B475` | Primary CTA fills, active nav rule/icon/label, `3px` progress bars, selected radios/switches | Single deliberate accent; used sparingly in Player |
| On Accent Ink | `#090B0F` | Primary CTA text & icon (`Resume Episode 14`, `Play`, `Retry`, `Save`) | High contrast (`> 9:1`) on `#D4B475` |
| Primary Text | `#F4F3EF` | Titles, section headings, active list labels, wordmark | High readability (`> 16:1` on `#090B0F`) |
| Secondary Text | `#A5A6AD` | Studio/year/dub metadata, tabular timestamps, inactive nav labels, helper descriptions | Accessible (`> 7:1` on `#090B0F` and `#14171D`) |
| Error / Destructive | `#FFB4AB` | Source/sync/playback error copy and destructive remove actions | High legibility on dark surfaces |

---

## 3. Typography (`Manrope`)

Single versatile geometric sans-serif family **Manrope** across weights (`400`, `500`, `600`, `700`) with `fontFeatureSettings = "tnum"` (`tabular-nums`) for all episode counts, progress timestamps, durations, and dates.

| Token | Size / Line Height | Weight | Tracking | Role |
| --- | --- | --- | --- | --- |
| `display-lg-mobile` | `32sp / 38sp` | `700` | `-0.025em` | Hero / Anime Details titles (exempt from 3-size body limit) |
| `headline-lg` | `28sp / 34sp` | `600` | `-0.02em` | Top-level page titles (`Explore`, `Library`, `Schedule`, `You`) |
| `headline-sm` | `18sp / 24sp` | `600` | `-0.01em` | Section headers (`Continue watching`, `Episodes`), brand wordmark |
| `body-lg` | `16sp / 24sp` | `400` | `0em` | Primary list titles, sheet headers |
| `body-md` | `14sp / 20sp` | `400` | `0em` | Body synopses, dialog descriptions, row titles |
| `body-sm` | `12sp / 18sp` | `400` | `0.01em` | Metadata (`Madhouse, 2023, English dub`), timestamps (`18:12 / 24:00`) |
| `label-lg` | `14sp / 20sp` | `500` | `0.01em` | Primary buttons, tabs, filter controls |
| `label-md` | `12sp / 16sp` | `500` | `0.02em` | Bottom navigation labels, calendar day headers |

---

## 4. Layout, Spacing & Shapes

- **Phone Margins & Gutters**: `20dp` outer horizontal margins (`16dp` gutters between grid items and sections; `24dp` vertical rhythm between shelves).
- **Radii**: `8dp` for posters, thumbnails, buttons, inputs, and chips; `16dp` top corners for modal bottom sheets; `0dp` drop shadows.
- **Hairline Separation**: Prefer `1dp` `#24262B` dividers and open whitespace over wrapping every list item inside bordered cards.

---

## 5. Components & Interaction States

- **Primary CTA**: Solid `#D4B475` fill, `#090B0F` ink text, `8dp` radius, `minHeight = 48dp`, sentence case (`Resume Episode 14`, `Play`, `Retry`, `Continue`, `Apply`).
- **Secondary / Outline Actions**: `#14171D` fill with `1dp` `#24262B` border and `#F4F3EF` text (`Switch source`, `Reset filters`).
- **Episode & Progress Indicators**: `3dp` `#D4B475` bar over `#24262B` track flush below `16:9` stills or `2:3` posters; zero text overlaid on artwork.
- **Selection Controls**: Connected segmented toggles for mutually exclusive modes (`English Dub` / `Japanese Sub` / `Other`, `All airing` / `In library`, playback speed); `#D4B475` radio circles and switches for stream variants and preferences.
- **Dialogs, Sheets & Snackbars**: `#14171D` surface with `1dp` `#24262B` border; snackbars include single `#D4B475` action (`Undo`).
- **Non-Populated States**: Dedicated shimmer skeletons (`#1E2024`), quiet empty views with clear reset action, and concise error panels with `Retry` + `Switch source` recovery.

---

## 6. Navigation Architecture

- **Primary 5-Tab Bottom Bar**: `Home`, `Explore`, `Library`, `Schedule`, `You` on flush `#090B0F` with `1dp` `#24262B` top rule. Active state uses `#D4B475` icon, `#D4B475` sentence-case label, and a `2dp` `#D4B475` top indicator line (no oversized pill).
- **Home Header Restraint**: `Yakusoku` brand lockup left + single `Search` button right (`48dp` target). Settings lives inside `You` (`15-you-hub` -> `20-settings`).
- **Back Navigation**: Standard top-left back arrow on secondary/nested screens (`Anime Details`, `Search`, `Taste profile`, `Watch history`, `Viewing statistics`, `Extension Hub`, `Settings`, `Account and sync`, `Player`).

---

## 7. Motion & Accessibility

- **Motion**: `160ms` fast transitions (`cubic-bezier(0.22, 1, 0.36, 1)`) for tab switches, sheets, and player HUD fades; zero idle pulsing loops; respects system `reducedMotion` / `AnimationIntensity` preferences.
- **Touch Targets & Insets**: Minimum `48 × 48dp` hit areas on all icon buttons, rows, and player HUD controls; `WindowInsets.safeDrawing` / `statusBarsPadding` / `navigationBarsPadding` applied across every screen.
- **Font Scaling**: Two-line wrapping without mid-word clipping at `1.3×` font scale across titles, rows, and buttons.

---

## 8. Prototype Flows (Voyager Navigation Map)

> Note: Stitch CLI (`v0.13.0`) generates individual screens and design systems without canvas hotspot linking; these 11 flows are formally documented here and in [prototype-flows.json](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/design/stitch-final/assets/prototype-flows.json) for Jetpack Compose implementation.

1. `01-home` -> `02-anime-details` -> `12-stream-selector-ready` -> `09-player-controls`
2. `01-home` (Continue Watching) -> `09-player-controls` (auto-resume remembered match) or `12-stream-selector-ready` (no unique match)
3. `03-explore` -> `04-search-active` -> `02-anime-details`
4. `06-library` -> `02-anime-details`
5. `08-schedule` -> `02-anime-details`
6. `15-you-hub` -> `16-taste-profile`
7. `15-you-hub` -> `17-watch-history`
8. `15-you-hub` -> `18-viewing-stats`
9. `15-you-hub` -> `19-extension-hub`
10. `15-you-hub` -> `20-settings`
11. `15-you-hub` -> `21-account-sync`
