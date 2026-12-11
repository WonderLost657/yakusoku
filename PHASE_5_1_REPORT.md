# Phase 5.1 — work in progress

## Capability inventory and intended destinations

| Existing capability | Destination |
| --- | --- |
| Stream language, quality, selector, remembered stream, audio/subtitle languages, taste language override | Personalization: watching preferences |
| Discovery explanations, language filtering, diversity, dismissed-title restoration | Personalization: discovery |
| Eight taxonomy dimensions, search, selected-only, like/dislike/exclude/clear | Personalization: content preferences |
| Engine selection, recording, explicit clear and inferred reset | Personalization: advanced settings |
| Inferred interests, shifts, negatives, uncertainty, conflicts, character and conditional preferences, playback signals, snapshots, evidence and corrections | Personalization: inferred taste |
| History export and deletion | Watch history, linked from statistics and You |
| Date range, overview metrics and JSON/CSV export | Statistics overview |
| Activity, time buckets, calendar and hourly charts | Viewing habits |
| Title search, filters, interactions, episodes and edition timelines | Anime and episodes |
| Content dimensions, title/episode/time weights and coverage | Content breakdown |
| Behavioural observations | Viewing habits and recorded activity |
| Playback choices and reliability | Playback experience |
| Taste, snapshots and personalization link | Your taste |
| Recommendation evaluation | Recommendations |
| Recording, coverage, health and ML readiness | Advanced diagnostics |

Existing analytics and preference stores remain authoritative. Phase 3 documents missing data and metric limitations.

## Implemented so far

- Personalization opens with an evidence-filtered, spoiler-safe taste summary and real language and resolution controls. Separate pages retain playback, discovery, content and advanced controls. Search opens matching content categories; page and filter state use Compose saved state.
- Statistics uses the consumer-facing title. Its summary prioritizes recorded active time, distinct anime and episodes, and edition-aware rewatch sessions. It adds a session-start chart, a compact activity calendar and genre rows with the existing coverage and denominator information. Detailed screens and exports continue using the existing queries and contracts.
- Existing statistics sections were renamed and reordered for clearer discovery. This is not yet the requested seven-group navigation.

## Verification and outstanding work

- `:app:assembleDebug` and focused Viewing Intelligence export, content-weight, date-range and metric tests passed (14 tests). These do not establish full functional parity.
- Signed ARM64 debug APK: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`. SHA-256: `f5279fbf2d315297d1b8c1ef3efec9757ec0e4983b63f77950aa2f524446deea`. `apksigner` verifies Android Debug signature; native libraries are ARM64 only.
- Complete the seven-group navigation, detailed inferred-profile and evidence presentation, privacy links, and comprehensive parity and reactive behavior tests. Review content selection on small screens and ensure explicit and inferred preferences remain distinguishable.
- Native verification remains pending. Check both overviews, all detailed destinations, evidence and corrections, privacy and export, empty/loading/error states, screen rotation, back navigation, small screens, large text, and chart accessibility with real data.
- No backend migrations or scoring changes were made.
- Native attempt: the x86_64 APK installed on `Medium_Phone_API_37.0`, but cold launch reported an app ANR. A retry after Gradle finished still returned a null UI automation root. No after screenshots or visual acceptance are claimed.
