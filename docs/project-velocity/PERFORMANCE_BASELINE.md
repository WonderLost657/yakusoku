# V1B · Host baseline and device protocol

Linux x86_64 i7-5600U, about 15 GiB RAM, Gradle 8.13 offline, debug unit tests. Domain worker Java 17.0.14, max heap 512 MiB. Host had swap in use and varying load. No dedicated CPU, stable thermal control or phone. These are diagnostic runs. Avoid comparisons across engines, processes, devices or different fixtures.

## Reproduce from root

```sh
VELOCITY_BENCH=1 ./gradlew --offline --max-workers=1 --no-parallel :domain:testDebugUnitTest --tests '*VelocityBenchmarkTest' --rerun
grep 'V1 ' domain/build/test-results/testDebugUnitTest/*Velocity*.xml
VELOCITY_BENCH=1 ./gradlew --offline --max-workers=1 --no-parallel :domain:testDebugUnitTest --tests '*VelocityBenchmarkTest' --tests '*UnifiedReadingTest' --tests '*DomainTest' --tests '*Viewing*Test' --rerun
./gradlew --offline --max-workers=2 --no-parallel :app:testDebugUnitTest --tests '*IntegrationAndBenchmarkTest' --tests '*ContentSenseBenchmarkTest' --tests '*YtiePerformanceBenchmarkTest' --tests '*RecommendationCatalogScaleTest' --tests '*AccountRouteTest' --tests '*MangaPersonalStageM4Test' --tests '*MediaSelectorTest' --rerun
grep -hE 'BENCH|_ms=|^500 ' app/build/test-results/testDebugUnitTest/TEST-*.xml
./gradlew --offline --max-workers=1 --no-parallel :app:testDebugUnitTest --tests '*RecommendationCatalogScaleTest.LATENCY*' --rerun
python3 docs/ytie/viewing-intelligence/benchmark.py
(cd backend && .venv/bin/python tests/benchmark_account_sync.py --sizes 1000,10000)
```

Save XML before each rerun. Use cached SDK and dependencies and a JDK 17 HotSpot worker with thread allocation accounting. The isolated legacy run also used `-I /tmp/velocity.init.gradle` containing the following test-only JVM option.

```groovy
allprojects {
    tasks.withType(Test).configureEach {
        jvmArgs '-Xlog:gc:file=/tmp/velocity-gc-%p.log:uptime'
    }
}
```

## Deterministic kernel run

[VelocityBenchmarkTest](../../domain/src/test/java/tachiyomi/domain/tasterank/VelocityBenchmarkTest.kt) isolated, fixed timestamp, no production data. XML prints operation, first wall ns, warm median and nearest-rank P95 ns, median current-thread CPU ns, median allocated bytes, process collections over warm loop and output count/hash. First means first measured invocation per row in a shared worker, **not** cold process. Six warmups then 40 samples, P95 observation 38. Counters include probe overhead. GC may include unrelated work. No forced GC. Allocations are churn, not peak live memory. Checksum/count checks detect drift, not semantic proof. Mixed domain run 74 passed including domain oracles.

Hourly UTC starts plus one minute timed windows, overlapping timeline intervals, valid seek envelopes, 1,000 ENGAGED returns across 100 works, explicit drama, deleted work and action watermark reconstruction, shared projection. Manga IDs and titles are synthetic, two genres each, varying scores and 10% library. Dedup adds 10% duplicates. Retrieval includes channel sorting. Score deliberately covers every row with empty positive vector and empty library roots. MMR uses all eligible scores before windowing. Rank uses real profile and prebuilt pool, catalog includes extraction, consolidation, taxonomy and vector building. Both verify exact ordered top 20 against the reference. Separate probes cannot be summed. N=100 approximates editorial scale, 500–5,000 stress scaling beyond the current 240-item manga pool. No synthetic action implies preference in production.

|Probe|First ms|Median ms|P95 ms|CPU ms|Bytes/op|GC|Count or hash|
|---|---:|---:|---:|---:|---:|---:|---:|
|calendar100|52.663|0.737|20.802|0.541|74400|0|100|
|timeline100|274.038|1.312|1.641|1.255|32224|0|199|
|calendar1000|5.327|2.665|5.570|2.457|596488|0|1000|
|timeline1000|6.848|1.956|7.941|1.863|321928|0|1999|
|calendar10000|66.051|4.932|47.810|4.785|5225488|2|10000|
|timeline10000|8.632|4.890|8.805|4.619|3133600|1|19999|
|validation|29.495|0.696|2.567|0.704|168|0|5000|
|ledger|50.623|3.861|8.074|3.806|909428|0|100|
|fusion|13.420|10.918|14.548|9.509|1398064|0|2|
|correct|14.716|4.394|7.196|4.195|1223880|0|2|
|transfer|0.656|0.040|0.047|0.044|3392|0|1|
|normalize100|8.547|5.162|13.239|4.809|934248|0|200|
|dedup100|1.791|0.068|0.104|0.072|18088|0|100|
|retrieve100|17.341|3.104|6.866|2.668|203752|0|100|
|score100|15.806|0.866|9.628|0.824|111584|0|90|
|mmr100|114.158|3.640|6.385|2.939|538712|0|20|
|rank100|9.800|6.218|9.407|5.907|876400|0|-1610035673|
|catalog100|9.628|7.600|9.959|6.857|1319728|0|-1610035673|
|normalize500|14.764|14.177|38.732|13.024|4551416|2|1000|
|dedup500|0.277|0.166|0.522|0.174|72408|0|500|
|retrieve500|17.692|4.803|11.705|3.695|621464|0|232|
|score500|89.351|4.570|19.077|3.584|557040|0|450|
|mmr500|8.522|2.314|5.086|2.228|8896|0|20|
|rank500|7.511|8.182|16.221|7.045|896856|0|1782943314|
|catalog500|15.987|15.665|248.836|13.376|5045824|1|1782943314|
|normalize1000|10.033|13.073|47.104|7.404|8280360|3|2000|
|dedup1000|0.460|0.342|0.723|0.350|144504|0|1000|
|retrieve1000|8.303|7.764|16.560|6.368|1066448|0|247|
|score1000|9.902|2.577|13.160|2.234|981840|0|900|
|mmr1000|6.882|2.766|4.234|2.589|12632|0|20|
|rank1000|11.494|11.155|77.418|9.209|1336856|1|1002727413|
|catalog1000|76.296|20.256|94.764|16.990|9622832|3|1002727413|
|normalize5000|39.374|40.927|204.032|35.574|41377328|9|10000|
|dedup5000|1.727|1.820|2.555|1.768|713048|0|5000|
|retrieve5000|29.935|19.920|25.800|17.627|4574888|1|256|
|score5000|7.158|9.163|13.077|8.550|4908176|1|4500|
|mmr5000|7.393|7.892|11.962|7.648|48728|0|20|
|rank5000|22.034|19.686|45.823|18.503|4755848|1|-170234415|
|catalog5000|96.967|60.298|185.457|52.117|46211880|8|-170234415|

## Viewing SQL

[Existing temporary SQLite fixture](../ytie/viewing-intelligence/benchmark.py), Python 3.14.4, SQLite 3.46.1. Production query text after ANALYZE and reopen. Each cell is first call / median of six subsequent calls in ms. No tail inference. Page timing includes Python UTC grouping. Concurrent Gradle work makes absolute figures exploratory.

|Events / sessions|Overview|30-day overview|Event counts|30-day events|Activity|Session update|
|---|---|---|---|---|---|---|
|10k / 1k|6.08 / 4.80|5.16 / 5.35|11.14 / 10.05|9.98 / 10.44|7.97 / 3.04|0.36 / 0.15|
|100k / 10k|70.38 / 68.86|7.90 / 7.15|164.19 / 210.93|49.25 / 77.63|63.13 / 47.99|0.28 / 0.15|
|1M / 100k|693.89 / 548.35|8.89 / 6.64|1646.87 / 2219.40|20.89 / 21.28|655.43 / 569.32|0.31 / 0.18|

Histories span 18, 183 and 1828 days. Three measured indexes total 438272, 4411392 and 44601344 bytes respectively. No schema change. The short window includes all 18 days in the smallest case.

## Integration runs

37 app tests passed. Single durations below include Robolectric, dispatch and/or SQLite overhead. No distribution inferred.

|Fixture|Observed ms|
|---|---|
|YTIE 1,000 queued / flush / 100×50 events incl. creation, validation, dedup and write|32.91 / 235.25 / 4359.78|
|500 sessions and timelines / average query / average feature extraction|2694.63 / 2.66 / 10.96|
|ContentSense 200 extract / persist / similarity / attach (1700 attachments)|103.20 / 833.86 / 98.11 / 405.40|
|BehaviourSense 60 titles rebuild / no change / single update / read|1556.27 / 22.03 / 77.72 / 16.79|
|TasteFusion 200 titles rebuild / no change / single / profile read|489.03 / 320.64 / 444.61 / 26.24|
|Phase 1F anime coordinator 1k cold median / cached median|593.71 / 5.30|
|Anime scale fixture 1k, 5k, 10k, 25k feature build|144.73 / 580.48 / 804.60 / 2700.97|
|Same fixture normalized rank|10.67 / 21.37 / 33.18 / 76.06|

The suite also exercises technical failure, replay, explicit correction, reset, deletion, persistence and reading opt-in. IDs and timings in older integration probes can vary. Zero coordinator fields beyond 1k denote omitted calls. Learned microprobes do not authorize learned serving. See [sync measurements](PYTHON_BACKEND_OPTIMIZATION_PLAN.md).

## Legacy catalogue #0083

`RecommendationCatalogScaleTest` exercises LocalAnimeRecommendationEngine. N=500 ms. Existing 10 warmups, 30 measured samples, index 15 and 28, unchanged strict limits.

|Environment|Cold call|Warm median|Warm P95|
|---|---:|---:|---:|
|M5 full|1186.542|109.974|166.072|
|M5 isolated|43.412|55.883|72.894|
|V1 mixed|107.235|105.011|474.420|
|V1 isolated|50.868|45.003|61.845|
|Must be below|1000|250|500|

Mixed maximum 634.781 ms. Prior #0083 also missed P95 at 200 (555.642 ms) after regex reuse. G1 logged 41 pauses totaling 415.563 ms, maximum 40.094 ms across the entire isolated worker. No synchronized failing trace. No causal GC verdict. Suite order, JIT/class loading, memory residency, competing compilation and scheduler delays remain confounded. Mixed and isolated use different worker limits. Even isolated execution can be slower. Mixed domain catalog5000 median 34.030 ms versus isolated 60.298 ms, same ordered hash. Do not subtract runs to estimate overhead.

Next alternate five fresh processes per cell, same synthetic data, 512 then 1024 MiB worker heap, one then two workers, isolated versus fixed predecessor suite. Hold daemon, compilation and CPU governor fixed. Record actual forks, JFR allocation stacks, monitor waits, JIT and GC timestamps alongside sample boundaries. Distinguish increasing normalization, scoring, sorting and franchise work from pauses. Repeat outside Gradle with identical classpath before attributing harness cost. Keep original gate and all misses.

## Android evidence still required

Only a stopped API 37 emulator listed. No recovery attempted. Existing `:app:benchmark` build type inherits release, profileable, non-debuggable, debug signed. Verify shrink enabled, matching package `xyz.jmir.tachiyomi.mi.benchmark` and fixture-only account before use. `app/src/main/baseline-prof.txt` has 37,789 lines. Check packaged dexopt assets and install status. Generator's Manga, Updates, History, More and Settings text selectors need validation against current tabs. Required-profile mode is opt-in. No fully-drawn marker found. LeakCanary dependency commented out except Plumber. No app-wide StrictMode findings collected.

1. Reserve one physical ARM64 test phone, record OS, ABI, refresh rate, battery, thermal state, storage, build SHA, compiler mode, locale and animation scale. Use disposable seeded profiles only. Separate first install, process cold with persisted data, warm activity, hot resume, empty and populated caches, offline and controlled network. Never clear a personal install.
2. Run `./gradlew :macrobenchmark:connectedBenchmarkAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=tachiyomi.macrobenchmark.ColdStartupBenchmark,tachiyomi.macrobenchmark.WarmStartupBenchmark,tachiyomi.macrobenchmark.HotStartupBenchmark`. Validate connected-task availability with `:macrobenchmark:tasks --all`. Run each group five times (10 iterations per method), separate None, Partial disabled and Full. Add `-Pandroid.testInstrumentationRunnerArguments.yakusoku.requireBaselineProfile=true` only after package verification. Save benchmark JSON and local redacted Perfetto traces.
3. StartupTimingMetric gives initial display. Separately time launch to unlocked usable Home or actionable offline/locked state with working navigation. Add a benchmark-only readiness assertion and trace marker in V7. Never substitute activity launch completion. Measure cache hit/miss to first actionable rail and Details, then image completion separately.
4. Repeat paired Anime/Manga reversal and Back, Explore pagination, Details and source match, populated Library fling, statistics range, reader page/chapter turn, MPV first frame, seek, PiP and resume. Use the same permitted local media and a separate approved extension case. Repeat 50 times per condition across runs. Record FrameTimingMetric and FrameTimeline missed deadlines per rendered frame at fixed Hz, input-to-visible duration, slowest frames and failed attempts.
5. Correlate main and binder threads, scheduler waits, IO, class loading, SQLite, GC, image decode and GPU queues in Perfetto. Compare Studio sampled CPU, heap retained after idle, native allocations, PSS and descriptor counts in separate diagnostic runs. Enable disk/network StrictMode only in diagnostics. Capture ANR stack and blocked owner before retry. Split transport wait, response bytes, JSON decode, transaction, queue delay and worker CPU using local synthetic traces. Do not record URLs, credentials or history. Thermal throttling invalidates matched comparisons, retain the run separately.

[V6 PostgreSQL and ASGI baseline](V6_PERFORMANCE_COMPARISON.md) records both runs and measurement boundaries.

## V7 runtime checkpoint

See [V7 comparison](V7_PERFORMANCE_COMPARISON.md) for host widget allocation replay and unmeasured Android baselines.
