# V1B · Work ordered by risk and measured cost

[Measurement definitions and runs](PERFORMANCE_BASELINE.md). Confidence applies to the stated observation. No host result establishes phone impact.

|Order|Observation and confidence|Discriminating experiment and decision|
|---|---|---|
|1 · startup|High confidence in historical hang reports, low in cause. AppModule:512 posts NetworkHelper, AnimeSourceManager, both DB wrappers and AnimeDownloadManager to the **main executor**. Lazy SQL open may happen later.|Trace enqueue, each first resolution, actual DB opens, provider initialization, first frame and usable state. Defer only independent work with measured main cost. Rust cannot remove a binder or lock wait.|
|2 · statistics|High host cost. At 1M events eventCounts takes 2219 ms warm versus 21 ms in last 30 days. Overview and UTC activity exceed 500 ms at 100k sessions. Kotlin 10k timeline median under 5 ms on a different fixture.|Explain range and GROUP BY plans with realistic selectivity. Separate cursor paging and mapping. Reuse a range result within one read transaction if repeated. Test incremental totals only with deletion and timezone rebuild parity. Preserve all-time access.|
|3 · recommendation preparation|High allocation evidence. At 5k normalization consumes 41.38 MB/op, catalog 46.21 MB, rank alone 4.76 MB. 8 collections per 40 catalog runs. Anime 25k build also dwarfs rank. Medium for common pools.|Measure actual 15×5 rails and 20-item pages. Compare avoiding re-normalization on unchanged inputs against a batched combined native prototype. Include metadata revision and consent in invalidation. No extra provider calls.|
|4 · persistence and workers|Single-run medium confidence. 5k writes 4.36 s, 500 timeline saves 2.69 s. Envelope validation alone below 1 ms on simpler inputs. Behaviour rebuild 1.56 s, incremental 78 ms. CS persistence 834 ms.|Separate fixtures, codec, dedup queries, transaction, checkpoint queue age and dispatcher wait. Reuse existing batches. Never delay critical progress to improve throughput.|
|5 · fusion|High structural cost, medium timing. Skip ~66% of full, single ~91%. Full evidence, corrections, metadata timestamps, library and previous profile loaded before comparison.|Time each read. Verify #0103 before using compact revision signals. Compare Kotlin change detection and snapshot reuse before FFI.|
|6 · source and catalogue latency|At most two repository requests in flight, five editorial sections, 20 s request timeout, 350 ms search debounce. Three cooperative source attempts can consume ~24 s plus scheduling. No live timing.|Trace queue, connection, server, bytes, decode, matching, cache and render separately. Preserve provider cooldown and manual choice. Check repeated copying of rows on pagination, cumulative O(p²) for p equal pages.|
|7 · legacy #0083|High variance, low attribution. Legacy mixed P95 near 500 ms while isolated passes easily.|Run controlled matrix in baseline. Capture allocation stacks and class warming. Do not tune statistical TasteRank against legacy timings.|
|8 · sync|Local 10k replay 5.419 s, pull 2.768 s. No production query/lock data.|Instrument local request phases and isolated Postgres per [plan](PYTHON_BACKEND_OPTIMIZATION_PLAN.md).|
|9 · rendering and media|Unknown device cost. Crossfade overlaps compositions. Library artwork, decoded reader pages and video surfaces can dominate memory outside JVM counters.|Use paired frame, GPU, PSS, native heap, GC and descriptor traces. Separate first decode, warm image hit, extension init and stream startup. No engine rewrite.|

Do not treat high first-call values as steady state. Wall much greater than thread CPU suggests waiting or preemption, without identifying which. Allocation counts do not demonstrate a leak. No production network, energy, thermal, lock contention, peak Android memory or frame numbers yet.

V4 measured the [same-instant fast path](TASTEFUSION_OPTIMIZATION_REPORT.md) separately from reconstruction. Reassess later refreshes, writer occupancy and profile JSON before further numerical acceleration. See [mixed results](V4_PERFORMANCE_COMPARISON.md).

V6 measured and removed legacy per-key reads. [Journal measurements](V6_PERFORMANCE_COMPARISON.md) retain small-batch and contended retry tails as open performance risks.

## V7 runtime checkpoint

[V7](V7_ANDROID_RUNTIME_AUDIT.md) removed explicit main-executor DB warmups and projected widget IDs. Prioritize provider, main executor and first-use SQL tracing before further deferral.
