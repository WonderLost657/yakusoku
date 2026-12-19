# V5A · local processing audit

Clean fd4618af6. Reuse the [V1 inventory](VELOCITY_ARCHITECTURE_AUDIT.md), [range measurements](PERFORMANCE_BASELINE.md), [V4 reconstruction study](V4_PERFORMANCE_COMPARISON.md) and [privacy constraints](V4_STABILITY_AND_PRIVACY_REPORT.md). No device timing.

## Measured before production edits

Python SQLite 3.46.1, temporary files, production DDL and proposed statements, 25 warm observations after first call. At 200k events the combined eventWindow count/min/max scanned the time index (44.98 ms median). Separate scalar probes took 2.45 ms. Storage controls ran seven reads plus a count subscription. One snapshot took 47.06 vs 108.64 ms for seven reads, but 6.46 vs 5.95 at 10k. WatchHistoryScreen's scoped page bound a null local ID for canonical keys. SQLite still planned both OR branches and sorted. Canonical-only took 0.123 vs 2.790 ms. recordEvents already validates, chunks ID and dedup probes, serializes accepted events once and commits once. Its 401 aggregate reads took 6.41 vs 3.23 ms for three IN queries. Shared host under build load. Remeasure [final SQL](../../ytie/storage.py) after integration.

## Boundaries and remaining risks

- Anime and manga Library histories use separate databases, latest-per-title grouped views, substring search and unbounded legacy subscriptions. Latest ties and deletion semantics make a LIMIT rewrite unsafe. Watch history also resolves missing local anime and episode metadata per page. Selective deletion resolves titles individually. These are inspection findings without isolated latency evidence.
- ViewingIntelligence uses bounded keyset activity and crossing-window reads, exact medians and distinct episode counts. Health needs all retained event bounds. Preserve imported rows there. The expensive V1 event type breakdown still needs grouping. Reading duration remains a separate sum.
- CanonicalAnimeIdentity separates entry, season, franchise, external IDs and playback source. Manga provider matching repeats creator normalization on misses and compiles marker regexes per comparison. Measure full matchProvider. AniList aliases, extension preferences, bounded manual resolution and successful usage remain distinct from candidate scoring.
- MangaCatalogRepository has mutex-protected TTL feed/page caches, in-flight sharing and stale fallback. Preserve V3 request-local candidate preparation, V4 owner/time checkpoint and independent consented reading projection. History UI maps grow with visited pages. No measured cross-screen duplicate cache or retained heap finding.
- Settings constructs a new storage Flow on recomposition. SQLDelight maps each collection on queryDispatcher. Scope flow identity to composition. Main thread stalls remain unmeasured. No new collector, debounce, worker or persistence buffer.
- Anime and manga library workers, AccountSyncWorker, journal retries, corrections and deletion fences are outside the measured local queries. No change to scheduling, serialization contracts or transaction durability. Keep #0109 and #0106 separate.
