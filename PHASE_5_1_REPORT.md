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

The table is a destination inventory, not a completed parity audit. Except for the earlier native captures and 43 focused tests listed below, individual destinations and their production behavior remain unverified. Existing analytics and preference stores remain authoritative. Phase 3 documents missing data and metric limitations.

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

## Acceptance continuation: 2026-12-11

- A fresh, read-only, wiped Android 37 x86_64 emulator was launched headlessly with Wi-Fi and mobile data disabled. The existing x86_64 debug APK was installed into that disposable instance. No account was signed in and no synthetic records were added to an existing database.
- Two force-stopped cold launches reported display times of 17,068 ms and 22,411 ms. A third `am start -W` exceeded a 25-second timeout. Logcat recorded ANRs for `com.google.android.gms.persistent`, not an ANR for the app during this limited run. Emulator ANR files were not readable by the shell. These results neither establish the cause of the earlier app ANR nor prove it fixed. Warm launches and a settled repeat remain necessary.
- Existing screenshots reviewed: `docs/ytie/phase-5-1/stats-after.png` shows populated overview metrics and charts; `content-after.png` shows all eight taxonomy groups. They do not establish populated taste, detail-page parity, accessibility or large-font acceptance.
- Correction scope requires further review: `clearInferredFeatureCorrection` removes the same feature from explicit preferred, disliked and excluded sets as well as global inference corrections. The UI labels the action “Clear”. The existing test expects that deletion; it does not establish that users intend to clear an independently set explicit preference. See project memory issue #0039. No correction semantics were changed in this continuation.
- Focused regression `clearing global rejection preserves unrelated preferences and title rejection watermark` passed against the SQL-backed test repository. It verifies an unrelated explicit preference and same-feature title rejection survive, and the active title rejection recreates the watermark. It does not verify a process restart, UI, sync or recommendation invalidation.
- `:app:testDebugUnitTest` with that single test and `:app:assembleDebug` passed. The rebuilt ARM64 debug APK is `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`, SHA-256 `4cf1d3380cd502956aa16bea3c4960ca48c826f2b04b13bb1a569f1e642df3be`. `apksigner verify --print-certs` verified its Android Debug certificate. The earlier hash above identifies the previous build.
- Sparse and dense populated taste profiles, seven groups, all requested device sizes and font scales, touch targets, destructive actions, journeys A–G, recommendation invalidation after a correction, process restart and account sync compatibility remain unverified. The destination inventory above must be checked against the Phase 2 and Phase 3 interfaces before declaring functional parity.
