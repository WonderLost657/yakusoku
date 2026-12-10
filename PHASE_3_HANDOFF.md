# Phase 3 handoff

Base `8b190443d`. Existing scope is Phase 3 Viewing Intelligence.

- [x] Read Phase 1F and Phase 2 materials, YTIE storage, and approved 18 Viewing Stats Stitch reference.
- [x] Replace the You-menu anime statistics destination. Add shared local date filters, analytics sections, title search and sort, content facet selection, and edition timelines.
- [x] Add SQLDelight queries, metric definitions, observable invalidation, scoped in-memory report cache, and aggregate JSON/CSV export.
- [x] Extend existing YTIE session checkpoints with bounded timestamped active windows. Keep imported data and legacy intervals readable.
- [x] Pass 271 domain tests and 66 focused app tests. Verify signed ARM64 APK and SHA-256. The combined full-app run was terminated before completion.
- [x] Refine ContentSense aggregates to selectable Titles / Episodes / Active time with per-measure denominators, and add a date-filtered per-title interaction panel.
- [x] Upgrade an isolated Android 17 (API 37) emulator from Phase 2 and capture native screens using synthetic fixtures. Retest the calendar fix on the rebuilt APK.
- [ ] Extend remaining partially supported metrics listed in PHASE_3_REPORT.md where genuine data permits.

UI entry is `StatsTab` in You. Query layer is `viewing_intelligence.sq`, assembled by `ViewingIntelligence`. Unit calculations and metric contracts are in `ViewingMetrics.kt`. SQLDelight listens to the existing source tables. A database update drops the screen's six-entry report cache and cancels obsolete queries. No derived history survives a screen visit. Calendar bins split at local midnight. Historical session totals with both boundaries within range are shown separately from timestamped active activity.

Run domain tests, focused app tests, and `:app:assembleDebug` separately with `--max-workers=2`. Run one Gradle command at a time and avoid edits mid-build. Verify with:

```
./gradlew --max-workers=2 :domain:test
./gradlew --max-workers=2 :app:testDebugUnitTest \
  --tests "eu.kanade.tachiyomi.data.ytie.YtieEngineAndStorageTest" \
  --tests "eu.kanade.presentation.more.WatchHistoryGroupingTest" \
  --tests "eu.kanade.tachiyomi.data.track.anilist.AnilistPlaybackTrackingTest" \
  --tests "eu.kanade.tachiyomi.ui.library.LibraryProgressPreservationTest" \
  --tests "eu.kanade.tachiyomi.ui.entries.anime.AnimeDetailsMetadataAndSourceTest" \
  --tests "eu.kanade.tachiyomi.ui.stats.ViewingIntelligenceExportTest" \
  --tests "eu.kanade.tachiyomi.data.viewing.ViewingContentWeightTest"
./gradlew --max-workers=2 :app:assembleDebug
```

The first focused run reproduced the known AniList fixture omission. The test fixture now provides its configured tracker, with the original assertions intact (`476891a55`). Native emulator uses the x86_64 APK. Deliver the separate ARM64 APK.

Benchmark command is `python3 docs/ytie/viewing-intelligence/benchmark.py`. Early benchmark caught a repeated sort in calendar preparation. The revised session-start query uses a composite index and keyset pages.

The current signed APK, 18 native captures, metric definitions, denominators, and limitations are recorded in PHASE_3_REPORT.md. For remaining work, add per-title rating and behavioural overlays using the same indexed canonical-key path, completion trends, returning-interest sequences, and finer scene-level alignment where real annotations exist. Do not present an inferred scene or an interpolated duration as measured.

Refinement notes for future work:

- Content measures are `Titles`, `Episodes`, and `Active time`. The active-time denominator is the measured sum across annotated watched titles; titles without stored time are excluded and the coverage line states how many contributed. Do not silently treat missing time as zero.
- The anime interaction panel reads up to 2,000 recent retained events for the canonical key, excludes imports, and intersects the selected range. If an event type is absent, show no value rather than inferring one.
- Reliability rates use successful recorded terminal outcomes ÷ recorded terminal outcomes; source shares require ≥10 outcomes; latencies require exactly one beginning and one successful terminal per session in range.
- Recommendation outcomes require a complete 24-hour follow-up window. Precision@K and similar ranking metrics remain unavailable without independent relevance labels.
- The current taste profile is date-independent. Snapshots are real snapshots, not reconstructed history.
