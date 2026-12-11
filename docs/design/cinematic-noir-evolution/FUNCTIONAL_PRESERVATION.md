# Functional preservation inventory

This is a visual-change risk map, not a subsystem architecture audit. Existing parity details stay in [`PHASE_5_1_PARITY.md`](../../../PHASE_5_1_PARITY.md) and reports. Never change meaning or destinations for visual convenience.

| Destination / visual area | Existing capability to preserve | Visual-change risk |
|---|---|---|
| Home and recommendation collections | All recommendation contexts, impression/selection instrumentation, library/completed exclusion and franchise cap | Reordering/hiding rows can change impressions and ranking feedback. Keep existing item identity/context and actual exposure semantics. |
| Explore/Search | Search providers, filters, privacy controls, query routing and recommendation context | Debounce, clear, filter or scroll changes can alter query/privacy behavior. Retain query, applied filters and scroll on detail/back. |
| Anime Details | Canonical identity, source matching/switch, seasons, episodes, tracking, synopsis, share, library/favorite, episode actions | Artwork transition must key by canonical identity. Source change must retain anime; action controls map to existing callbacks. Episode layout must retain swipe/selection/bulk operations. |
| Library | Entry metadata, categories, sorting, display mode, selection, progress and filters | Grid keys/density must not reset selection, category or scroll; progress remains same underlying source. |
| Schedule | Release dates, timezone conversion, notification and availability | Relabeling time must use current timezone semantics, not reinterpret release timestamps. |
| Player / stream/source selector | MPV lifecycle, controls, source/variant switching, audio/subtitles/speed/quality, lock, progress and episode navigation | Overlay hide, sheet bounds and orientation must not intercept gestures, pause video or alter MPV. Selection rows must preserve existing stream lifecycle and remembered variant. |
| Statistics | Seven group definitions, filters, selected date range, chart totals, export, SQL-backed queries | Visual smoothing/binning must preserve definitions; activity buckets count starts; historical durations use clipped intervals. Never imply unsupported time-of-day duration. |
| Personalization and content editor | Watching preferences, explicit polarity, inferred profile, confidence/evidence/spoiler reveal, discovery options and privacy | Keep inferred corrections separate from explicit polarity and title feedback. No sensitive feature label before reveal. Empty evidence is not neutral or negative. |
| Watch History | Session/legacy distinction, measured intervals, grouping, filtering, export, scoped deletion | Do not merge session and legacy coverage or imply measured intervals unavailable in legacy rows. Deletion labels must match exact scope. |
| Account/synchronization | Provider identity, sync scope, restore progress, consent/privacy controls, offline/error handling | Status must not claim synced before acknowledgement. Preserve provider principal and payload categories. |
| Settings/extensions/navigation | Existing toggles, source management, five destinations, saved stacks, back behavior and deep links | Adaptive navigation must not rename or drop destinations; state restoration keeps destination stack and scroll. |
| Accessibility/performance | Semantics, font scale, insets, efficient lazy lists and existing image-loader behavior | Overlay movement can break focus/gesture; unbounded effects can regress modest devices. Keep stable keys, bounded image sizes and no new startup work. |

Phase 5.1 source parity is documented as complete. Targeted automated checks and ARM64 debug APK were recorded; native populated profile, device restart and physical-device startup remain open. This design package makes no new functional or architecture claims.
