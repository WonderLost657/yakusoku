# Phase 3 handoff

Status: started; Viewing Intelligence is not implemented. Base: `8b190443d`.

## Checklist

- [x] Inspect Git state, Phase 2 report, TasteRank handoff and relevant YTIE contracts.
- [x] Add local-date to UTC boundary primitive and DST boundary tests (passed).
- [ ] Audit every requested metric against data and approved Stitch reference (`design/stitch-final/reference-code/18-viewing-stats.html`).
- [ ] Define metric registry and query contracts; implement bounded database aggregations.
- [ ] Implement all analytics, filters, export, reactive invalidation and Compose interface.
- [ ] Test deletion, privacy, regressions and workloads; benchmark and record conditions.
- [ ] Capture device screenshots or document pending acceptance; build signed ARM64 debug APK and report hash.

## Findings and next task

`YtieEventRepository` exposes paged playback sessions, edition-aware timelines and observable storage counts. `PlaybackSessionRecord` has active, media, pause, buffering and wall-clock totals, plus session timestamps. These totals alone do not establish how much activity occurred on either side of midnight or a filter boundary. Do not proportionally allocate them as measured activity. Watched intervals contain media positions and real-world duration but no UTC endpoints; pause and seek observations have UTC timestamps. Investigate raw event coverage before implementing temporal duration queries; show unavailable where exact allocation cannot be supported. Legacy history lacks reliable durations and must remain separate.

`EpisodeTimeline` is keyed by episode and edition; preserve this separation. Existing session deletion rebuilds the corresponding timeline and aggregate. Avoid a detached cache until deletion and recording invalidation are proven.

Next: inspect SQLDelight session schema and interval timestamps, then define a metric registry with source, denominator, coverage, filters and missing-data treatment. Add indexed queries before wiring the UI. Existing anime statistics now label the library progress total as an estimate. The episode fields named totalSeconds and lastSecondSeen are stored in milliseconds by PlayerViewModel; do not convert them as seconds. The statistics screen still needs replacement. No instrumentation, export, benchmarks, APK, or visual verification has been performed in Phase 3.

Focused test: `./gradlew :domain:testDebugUnitTest --tests 'tachiyomi.domain.viewingintelligence.ViewingDateRangeTest' --quiet` (passed; initial JUnit 4 import failure corrected to JUnit Jupiter). No Phase 4 or 5 work started.

`subscribeStorageStats()` currently observes the event count query, not playback-session changes directly. Do not rely on it alone for session checkpoint or deletion invalidation.
