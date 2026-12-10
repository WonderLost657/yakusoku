# Phase 3 Viewing Intelligence

Viewing Intelligence replaces the You-menu anime statistics destination. It reads existing YTIE playback sessions, timestamps, retained semantic events, ContentSense, TasteFusion, and TasteRank. In-app metric definitions and the overview export carry source, unit, coverage, date scope, and missing-data rules.

| Area | Implemented and supported | Coverage and remaining limits |
| --- | --- | --- |
| Viewing overview | Recorded sessions, distinct anime and episodes with active time, recorded episode completion, partial and incomplete counts, edition-aware episode rewatches, active/media/pause/buffering/wall time and active mean/median | Sessions must start and end inside date limits for duration totals. Completion is the player's reported policy result. All-time stored coverage uses edition timelines with the recorder's historical gap consolidation. Anime-level lifecycle completion and whole-anime rewatches are unavailable from these queries. |
| Current state and legacy | Current library size, distinct legacy-only history rows | Matching local episode IDs are excluded from legacy counts. Legacy rows provide no measured duration and do not supply activity intensity. |
| Patterns | Session-start counts by hour, weekday, day, week, month and year, calendar and hour-by-day heatmaps. Timed viewing charts split new measured windows by local midnight | Activity charts avoid assigning historical session totals to hours. Duration trends have coverage only for new timestamped checkpoints. Completion trends, interval between episodes, and returning interest are pending. |
| Anime and editions | Canonical title search, sorting, metadata filters, title and Watch History links, per-title interaction panel, edition-specific coverage and replay, seek and pause observations, expandable session rows | The interaction panel reads up to 2,000 recent retained events for the title, excludes imports, and intersects the selected range. Edition details show up to 500 recent records. Stored legacy media intervals may include short merged gaps. Views have no inferred scene descriptions. Per-title rating and behavioural overlays are pending. |
| Content | Observed title count by genre, themes, traits, storytelling, settings, tone, format, studio, release period, franchises and source material where metadata exists, selectable as **Titles**, **Episodes** or **Active time** | Each measure has its own documented denominator: watched titles, watched episodes, or measured active time across annotated titles. Active time excludes annotated titles with no measured time instead of treating them as zero, and its coverage line states how many titles contributed. Labels can overlap, so label shares are per-measure label sums over annotated watched titles, not a partition. Consumption-based weighting and fine-grained independently aligned scene breakdowns are pending. |
| Behaviour | App starts, details visits and dwell, revisits, searches and selections, library events and feedback counts | Counts cover recorded and retained events. Visitation and selection counts represent semantic events. Raw search text is excluded. Recurring-interest sequences are pending. |
| Playback preferences | Session stream-language, quality-label, source and final speed distributions, recorded changes | Session attributes represent final observations. Whole-duration track usage and remembered variant attribution are not measured. |
| Playback reliability | Request, confirmation, resolution, error and interruption counts, terminal result shares by source, sample sizes, observed buffering share and matched median/p95 latencies | Rates use successful recorded terminal outcomes divided by recorded terminal outcomes. A source share requires 10 outcomes. Latencies pair exactly one beginning and one successful terminal event per session within the date range, using the same app session clock. |
| Taste | Recent increases, long-term and negative affinities, confidence categories, evidence support, and real snapshots with a link to Personalization Settings | Current profile is date-independent. Affinity/confidence are model diagnostics. Snapshot dates use the shared interval. |
| Recommendations | Impression, selection and feedback event counts, attributed selection, follow-up playback and completion, sample coverage | Bounded existing evaluator input and retained history. Exposure outcomes are descriptive. Independent relevance labels and causal satisfaction are unavailable. |
| Data health and ML | Recording and retention, counts and date bounds, current process counters, ContentSense annotation counts, configured ranker, artifact validation, schemas and genuine label gates | Database bytes and deployment corpus status are unavailable here. Validated artifact summaries are read-only. Existing gate remains 120 linear / 500 MLP with validation requirements. |

Migrations 144–145 add indexes and a nullable serialized active-window field on existing playback sessions. New windows cover positive-progress checkpoints when real-world time is fully observed over short monotonic spans. Sessions with clock drift or ambiguous timing provide no interpolated windows. Recording, retention and playback-session deletion continue through YTIE. Export uses the Android document picker and contains aggregate overview metrics only.

## Refinement pass

- Content breakdown now offers **Titles / Episodes / Active time**. Each chip changes both the numerator and the printed denominator, so the percentage always matches the measure on screen. Active-time rows show formatted durations; titles without measured time are excluded and counted in the coverage line.
- The anime panel now shows recorded interaction evidence from retained YTIE events: first and latest retained interaction, details visits, details visits from search, active details dwell, and revisits. Imports are excluded and the date filter applies.
- Episode rows open the edition timeline; the panel reports recorded media coverage, replay, seek gaps, unobserved spans, and pause markers without inventing scene content.
- `median(samples: List<Long>)` moved into the domain layer and is unit-tested; the anime visit-gap and reliability latency sections reuse it.
- The calendar no longer looks up leading blank cells, which previously crashed a populated month starting after Monday.

## Tests

- `:domain:test` — 271 tests, 0 failures.
- Focused `:app:testDebugUnitTest` — 66 tests, 0 failures: YTIE storage/deletion (15), Watch History grouping (10), AniList playback tracking (23), library progress (4), Anime Details metadata routing (9), Viewing Intelligence JSON/CSV contracts (2), content-weight measures (3).
- The first regression run reproduced `AnilistPlaybackTrackingTest` missing its selected tracker mock. The fixture now returns the selected AniList tracker and retains the original assertion (`476891a55`).

## Migration check

Applied migrations 144 and 145 to a copy of a database produced by the Phase 2 APK. All 15 synthetic sessions retained their IDs, active durations, and interval payloads. New timing fields remained null, and SQLite integrity verification passed.

## Performance

Measured the production SQL and equivalent UTC day accumulation in a Python 3.14.4 harness using SQLite 3.46.1 on the Linux x86_64 development host. Each run created a fresh SQLite file with synthetic data, reopened it, and measured the first read and median of six subsequent reads. Host Gradle compilation was active during this run. These are query timings, with no Android rendering or physical-device inference.

| Events / sessions | History | All-time overview first / warm | 30-day overview first / warm | All-time events first / warm | 30-day events first / warm | Activity chart first / warm | Warm row update | Added index bytes |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 10,000 / 1,000 | 18 days | 5.84 / 13.70 ms | 20.93 / 10.64 ms | 11.37 / 14.05 ms | 38.49 / 32.04 ms | 10.51 / 10.29 ms | 0.17 ms | 438,272 |
| 100,000 / 10,000 | 183 days | 104.44 / 148.46 ms | 6.70 / 7.14 ms | 215.75 / 364.67 ms | 101.78 / 78.01 ms | 105.66 / 89.24 ms | 0.18 ms | 4,411,392 |
| 1,000,000 / 100,000 | 1,828 days | 928.57 / 830.53 ms | 14.88 / 7.17 ms | 2,113.32 / 2,585.83 ms | 21.44 / 22.18 ms | 304.88 / 352.67 ms | 0.16 ms | 44,601,344 |

The row update measures one SQLite transaction. The benchmark excludes YTIE reconstruction and worker processing. All-time event totals remain the most expensive read and run off the UI thread. The screen reuses unmodified reports in memory during navigation. SQL aggregates and keyset pages bound raw row loading.

## Signed artifact

- Committed checkpoints: `29d71f3c1`, `635a88c33`, `7ad250388`, `476891a55`, `50f58ea83`.
- The refined source was built with `./gradlew --max-workers=2 :app:assembleDebug --quiet`.
- APK `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (99,409,099 bytes).
- SHA-256 `7537ff4fc0374f901534b0a647e316b7fefa7d7f107aff5b6a516f7ae8cd10b4`.
- `apksigner` verified APK Signature Scheme v2 with `CN=Android Debug`. Certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`.
- APK native library directories contain only `arm64-v8a`.

## Native verification

Installed the x86_64 debug APK over Phase 2 on an isolated `Medium_Phone_API_37.0` emulator (Android 17, `emulator-5566`). The app upgraded its database to version 146. SQLite integrity verification passed, with all 15 synthetic session rows and 81 retained events present after the test session.

The overview reported 3 h 10 min active viewing, 15 playback sessions, 12 episodes watched, 3 h 45 min media consumed, and 3 / 3 known anime with ContentSense profiles. The date default was **Last 30 days**; **Today** correctly produced the explicit empty state with `Unavailable` durations and zero sessions rather than fabricated values.

Content breakdown was verified on all three chips:

- **Titles** — 3 titles, denominator `3` (e.g. Drama 2 · 66.7%, Adventure 1 · 33.3%).
- **Episodes** — 12 episodes, denominator `12` for the same label rows.
- **Active time** — 3 h 10 min, denominator `3 h 10 min`; Drama 2 h 6 min · 66.7%, Adventure 1 h 3 min · 33.3%.

Anime & episodes was verified for **Fixture • Harbour Lights**: 5 viewing sessions, 4 episodes, 0 marked complete, first Dec 1, 2026 · 14:30, latest Dec 7, 2026 · 14:30. Recorded interactions read 4 details visits and 1 details visit from search, with a latest retained interaction of Dec 9, 2026 · 22:19. Episode 1's edition timeline reported 61.8% recorded media coverage, 14 min 50 s covered with replayed spans, 2 pause markers, and explicit seek/unobserved ranges.

Playback preferences showed the recorded final values per session (JapaneseSub 5, EnglishDub 5, Unknown 5; 1080p 10, 720p 5). Reliability reported 0.8% observed buffering, 15 matched start observations with median 2 s / p95 2 s, and 15 matched resolution observations with median 800 ms / p95 800 ms. Recommendation performance reported 2 generated lists and 0 mature impression outcomes, with the 24-hour follow-up rule printed. Taste reported the current profile revision with no recorded affinities, and Data health reported 81 stored events (oldest Nov 29, 2026 · 12:30; newest Dec 10, 2026 · 22:28), 90-day retention, 15 stored sessions, 0 incomplete, 0 dropped, 0 persistence failures, 0 pending checkpoints, and the configured 120-label linear / 500-label MLP gate.

The emulator initially reported Android System UI and startup job ANRs. A restart recovered app rendering. Native testing then found a calendar crash on leading blank cells. The calendar fix was rebuilt, installed, and tested with December 2026, which starts on Tuesday and now renders a correct leading blank.

Captures are in `docs/ytie/viewing-intelligence/screenshots/`; fixture titles and counts are synthetic. The 18 captures cover the overview, the date menu, an empty range, activity and calendar charts, the anime list, the anime interaction panel, the edition timeline, all three content measures, playback preferences, reliability, taste, recommendation outcomes, data health, behavioural counts, and the expanded ML diagnostics.
