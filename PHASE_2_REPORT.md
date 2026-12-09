# Phase 2 Report — Personalization Settings & Watch History

Date: 2026-12-10
Base commit: `79e525a3c`
Feature commits: `cb5b837b6`, `da6021442`, `9b993d0a4`, `f883de157`
Documentation commit: the commit containing this file (`git log -- PHASE_2_REPORT.md`)

This phase exposes the intelligence already built in Phases 1A–1F. No recommendation
engine, tracking engine or preference store was rebuilt: YTIE, BehaviourSense,
ContentSense, TasteFusion and TasteRank keep their existing pipelines and storage.

## Capabilities

### Navigation
- The You menu now has two distinct destinations: **Personalization settings** and
  **Watch history** (`MoreScreen.kt`).
- The redundant standalone **Taste profile** row was removed; other You destinations are
  unchanged.
- The profile summary in the You header was simplified to library and watched counts.

### Personalization Settings (`PersonalizationSettingsScreen.kt`)
- Two top-level sections: **Your preferences** (explicit) and **Inferred taste profile**.
- Explicit preferences reuse the real playback infrastructure
  (`PlayerPreferences`, `AudioPreferences`, `SubtitlePreferences`), the recommendation
  preferences and the TasteFusion playback-language preference. There is no second
  preference store.
- Content preference editors span the ContentSense taxonomy dimensions with Like, soft
  Dislike, hard Exclude and Clear, plus search, a selected-only view and spoiler marking.
  Soft dislike and hard exclusion are distinct.
- Discovery controls are limited to effects TasteRank genuinely supports
  (`diversityLambda`, `maxPerFranchise`, completed/library exclusion, dismissed anime).
  Unsupported cosmetic controls (novelty, recency) were omitted rather than added.
- Recommendation engine section shows the active engine, engine-mode choice, a warning
  when learned ranking is unavailable, and the behavioural-recording switch.
- Inferred profile reads the real TasteFusion profile across all eight taxonomy
  dimensions: long-term/recent affinity, positive/negative/conditional signals,
  character-specific and anime-specific preferences, conflicted and uncertain entries,
  and confirmed preferences. Affinity and confidence are shown separately; no
  calibrated-probability claims are made.
- Each preference can be expanded into evidence: affinity, long/recent split,
  confidence, positive/negative evidence, effective independent count, distinct
  supporting anime, supporting anime, contradictions, provenance, last observation and
  confirmation status. Spoilers stay hidden.
- Conditional preferences show the real supporting combination, constituents,
  affinity, confidence, independent supporting anime, interaction contribution and
  limitations. Candidate hypotheses are labelled differently from strong evidence.
- Evolution is rendered from the existing bounded `TemporalProfileSnapshot` history,
  with an empty state when there is not enough history. Nothing is fabricated.
- Corrections are reversible: confirm/reject inference, like/dislike, correct, clear
  correction, and reset individual or all preferences. Rejected-inference watermarks
  are respected. Resetting the profile never deletes watch history.
- Engine controls distinguish label availability from deployment eligibility; no
  debug-only switch is presented as a consumer feature.

### Watch History (`WatchHistoryScreen.kt`)
- Backed by real YTIE playback sessions (paged from SQLDelight) plus compatible legacy
  history rows.
- Grouped by canonical anime identity, then by episode, then by session. Seasons and
  adaptations stay separate; rewatches are distinct sessions and are never collapsed
  into the latest episode.
- Group rows show artwork, title, episode/session counts and total recorded watch time.
- Session records show episode identity, UTC-stored / local-displayed start and end
  times (end is never manufactured), active watch vs media consumed, initial/final
  position, coverage, completion, resume/rewatch info, stream language/quality when
  known, and interruption state. Buffering and pauses are never counted as active
  watching.
- A compact interval timeline distinguishes watched, replayed and not-observed spans.
  Observed coverage is computed from recorded intervals only.
- Search by title/episode/number, newest/oldest sort, date-range presets (today, 7, 30,
  90 days) and completed/unfinished/rewatch filters. Expansion and filter state persist
  across interactions.
- Legacy rows are clearly marked and carry no invented sessions, durations, replays or
  timestamps. Legacy rows whose episode is covered by a loaded YTIE session are dropped
  to avoid double counting.

### Integration, privacy and deletion
- Per-session deletion goes through `YtieBehaviouralEngine.deletePlaybackSession`: it
  drops in-memory state, deletes the session and its raw events, rebuilds the affected
  episode timeline, recomputes anime aggregate counters, invalidates TasteRank caches
  and enqueues BehaviourSense → TasteFusion.
- Per-anime and clear-all deletion use the existing engine paths with confirmations.
  Clear-all can optionally clear legacy rows. History deletion is distinct from
  library/progress deletion and never removes the library, watch progress or backups.
- Watch history can be exported as JSON using the existing YTIE export document
  (flushed first, no URLs).
- No new cloud uploads; Firebase/Supabase behaviour is untouched.

## Tests
- New `WatchHistoryGroupingTest` (10 tests): anime identity grouping, legacy/session
  overlap de-duplication, no fabricated legacy durations, totals from recorded sessions
  only, title/episode/number search, date-range cutoff, completed/unfinished/rewatch
  filters, newest/oldest ordering, episode-number ordering and session collapsing.
- New integration test in `YtieEngineAndStorageTest`: deleting one playback session
  rebuilds the timeline and aggregate while leaving the other session and its events
  intact.
- `:domain:testDebugUnitTest` — passes.
- `:app:testDebugUnitTest` — 1080 tests, 2 skipped, 1 failure:
  `AnilistPlaybackTrackingTest > TrackEpisode await dispatches updateProgressFromPlayback for AniList()`.
  This is a pre-existing, unrelated MockK stub failure (`activeTracker()` has no
  configured answer) in untouched tracking code.

## Build
- `./gradlew :app:assembleDebug` — exit 0.
- APK: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (99,163,339 bytes)
- SHA-256: `acc95c6b78506e32730f12b62a9276e2b9a19eacd2257eb12270fb5a78966399`
- Signed with the Android debug certificate (`CN=Android Debug`, SHA-256
  `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`).

## Limitations
- **Visual verification is pending.** No emulator or device was attached
  (`adb devices` empty), so the You menu, explicit preferences, inferred profile,
  evidence, conditional preferences, evolution, grouped history, expanded sessions,
  filters and empty states were not captured as screenshots. Compilation and unit tests
  are not a substitute for rendering verification.
- Playback preference infrastructure is narrower than the ideal spec: there is no
  "no audio/subtitles", strict dub-only/sub-only, auto-quality or audio/subtitle
  language-range control today. Only real settings are exposed; unknown language stays
  unknown and soft preferences never exclude unknown availability. Remembered
  episode-specific stream selection is preserved because it lives in the existing
  selection path.
- Novelty and recency discovery controls were omitted: novelty is a fixed bonus and
  recency lives inside the computed profile, so exposing sliders would be cosmetic.
- Learning is not activated in this phase. There are 0 genuine confirmed labels, below
  the 120 (linear) / 500 (MLP) gates, so statistical TasteRank remains the active engine.
- Legacy history rows are one row per episode and cannot provide sessions, intervals or
  end times; overlap de-duplication only covers YTIE sessions loaded so far.
- Clear-all uses the existing `clearAllData` path, which also clears derived
  TasteFusion/BehaviourSense state (explicit preferences must be re-entered). It does
  not touch library, progress or backups.
- No emulator/device rendering, no Phase 3 viewing statistics and no Phase 4 cloud sync
  were started.
