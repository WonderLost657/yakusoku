# V4A · Intelligence processing

Starting tree clean at c48d3d146. See [V3 handoff](STAGE_V3_HANDOFF.md), [V1 measurements](PERFORMANCE_BASELINE.md) and [unified adapters](../manga-expansion/UNIFIED_TASTE_INTELLIGENCE_ARCHITECTURE.md). The Phase 1B–D checklist lives in YTIE_IMPLEMENTATION_CHECKLIST.md at the root.

## Production path

* YtieBehaviouralEngine checks consent, incognito and deletion generations around buffered event and playback writes. YtieEventRepositoryImpl persists envelopes, timelines and aggregates. SemanticFeatureExtractor resolves structured aliases and text separately. ContentSenseRepositoryImpl stores provenance and hierarchy. ReadingStore uses independent consent and source-local work keys.
* BehaviourSensePipeline serializes runs, checks pending alignment backfills, grouped counts, timeline and refresh maxima, corrections and feedback. It loads dirty inputs, estimates a baseline (including full runs at five dirty titles), saves title analyses and recomputes contrastive evidence. Its counts and maxima alone cannot prove equality after arbitrary upstream replacement. Playback errors and imported sessions are not negative taste signals.
* TasteFusionWorker defers playback and uses unique WorkManager work with KEEP or REPLACE. TasteFusionPipeline runs on IO under its own mutex. Rebuild combines evidence, corrections, library cold start, explicit and playback settings, feedback and content. The repository transaction replaces JSON, summary rows, checkpoints and historical snapshots. Successful publication calls the invalidator. Reading profiles and reversible transfer are separate on-demand projections. TasteRank statistical scoring and downstream evaluation consume results without writing priors back.
* Potential costs include dispatcher hops per dirty title, serialized writers, hierarchy queries and JSON decoding. No measured lock wait or GC attribution can be inferred from a wall-clock sample.

## Reproduce before optimization

Run at V4A with a warm offline cache. Use the same commands after changes. Read test XML before another run.

```sh
./gradlew --offline --max-workers=2 --no-parallel :app:testDebugUnitTest --tests '*TasteFusion*Test' --tests '*BehaviourSense*Test' --tests '*ContentSense*Test' --rerun
VELOCITY_BENCH=1 YTIE_UNIFIED=/tmp/original.jsonl ./gradlew --offline --max-workers=1 --no-parallel :domain:testDebugUnitTest --tests '*VelocityBenchmarkTest.unified' --tests '*UnifiedFixturesTest' --rerun
```

TasteFusionIntegrationAndBenchmarkTest seeds 200 titles, 800 alternating details/search events, 200 completed playback sessions and two structured features per title. It forces BehaviourSense, times forced fusion, then immediately invokes incremental fusion at identical fake UTC. Database and process are warm, with no explicit JVM warm-up, GC control or profile cache. The test asserts a skip. There is no rebuild, decay step, revision increment, write or invalidation on that branch. It still issues seven reads (active evidence, corrections, explicit choices, content times, library, state and profile), materializes all active evidence and decodes the profile. A +50 s step and one additional title exercise a miss. The old miss re-reads all evidence, builds unused summaries and reads every content profile. Seed and BehaviourSense time are outside fusion measurements.
