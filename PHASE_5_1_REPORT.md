# Phase 5.1 — progress and verification

## Capability inventory and destinations

| Existing capability | Destination |
| --- | --- |
| Stream language and resolution | Personalization overview and watching preferences |
| Stream selector, remembered stream, audio/subtitle languages and taste language override | Watching preferences |
| Discovery explanations, language filtering, diversity and dismissed-title restoration | Discovery and recommendations |
| Eight taxonomy dimensions, search, selected-only, like/dislike/exclude/clear | Content preferences |
| Engine selection, recording, explicit clear and inferred reset | Advanced settings and privacy |
| Inferred interests, shifts, negatives, uncertainty, conflicts, characters, conditional preferences, playback signals, snapshots, evidence and corrections | Your Anime Taste |
| History export and deletion | Watch history; linked from advanced settings |
| Date range, overview metrics and JSON/CSV export | Statistics overview |
| Activity, time buckets, calendar, hourly charts and behavioural observations | Viewing habits |
| Title search, filters, interactions, episodes and edition timelines | Anime and episodes |
| Content dimensions, title/episode/time weights and coverage | Content breakdown |
| Playback choices and reliability | Playback experience |
| Taste, snapshots and personalization link | Your taste |
| Recommendation evaluation | Recommendations |
| Recording, coverage, health and ML readiness | Advanced diagnostics |

Existing analytics and preference stores remain authoritative. Phase 3 documents missing data and metric limitations.

## Changes

Personalization opens with a spoiler-safe, evidence-filtered taste summary and real language and resolution controls. Separate pages retain playback, discovery, content and advanced controls. Explicit likes appear separately from inferred interests. Search opens matching content categories. Page and filter state use Compose saved state. Advanced settings links to history and data settings; inferred-profile reset asks for confirmation.

The inferred profile offers category browsing across all stored feature preferences. Individual preference inspection separates affinity, recent and long-term values, and confidence from optional diagnostic evidence. Spoiler-sensitive feature, pattern and character labels are hidden until revealed. Clearing a global inferred correction removes its explicit polarity, confirmation and rejection watermark, and deactivates the corresponding global rejection records. Other title-specific feedback remains active. A separate active title-specific rejection for the same feature can recreate a feature-wide watermark during the existing TasteFusion merge; clearing the global correction does not erase that separate feedback.

Statistics uses a consumer-facing title and seven groups. Its summary prioritizes recorded active time, distinct anime and episodes, and edition-aware rewatch sessions. The activity chart includes zero-activity dates; its calendar aligns cells to weekdays. Genre rows retain their existing coverage and denominator. Date filters, detailed reports, exports and analytics contracts are unchanged. Scroll state is retained per statistics destination.

## Verification

- `:app:assembleDebug` passed.
- Focused app and domain regression run: 43 tests passed, covering the statistics group mapping, activity date gaps, date filters, analytics units and exports, content measures, history grouping, YTIE storage/deletion, recommendation integration and correction persistence. This is not a complete functional parity audit.
- Signed ARM64 debug APK: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`; SHA-256 `2b03439d54a77b6d7eacafc426818e28f9d9e15b97449bd9163d221822757e9e`. Android Debug certificate verified by `apksigner`.
- Native x86_64 emulator review used the existing synthetic fixture. Captures in `docs/ytie/phase-5-1/` cover the earlier Phase 5.1 iteration and final Statistics overview, habits group, Personalization overview, content editor, advanced settings and empty taste state. The overview showed 3 h 10 min, 3 anime, 12 episodes and 0 rewatch sessions, matching the previous fixture report. The habits group and reset confirmation were opened; reset was cancelled.
- Initial cold launch reported an ANR. A fresh boot and settled retry rendered the app and allowed UI automation. The final launch also needed time to settle after installation.

## Remaining acceptance work

Review every final detail screen and visualization, including populated inferred preferences and spoiler reveal, exports and deletion without changing real user data, recommendation updates after corrections, empty/loading/error states, navigation restoration, small screens, large fonts, contrast and touch targets. End-to-end functional parity and full native visual acceptance are not yet complete. No backend migrations or recommendation scoring changes were made.
