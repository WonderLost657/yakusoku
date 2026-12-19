# V8H regression evidence


**Final app result at 897313028** — 487 passed in 66 XML suites, zero failures, errors or skips. Includes the cache cancellation case. The preceding focused run passed 55 across seven suites with zero failures, errors or skips. Those cases overlap the final selection. No counts added. The standalone DNS reproducer changed from UnknownHostException to CancellationException.
Use Gradle 8.13 offline, two workers, no parallel projects and the [V7 JDK init script and app selection](V7_PERFORMANCE_COMPARISON.md). Set JAVA_HOME to /usr/lib/jvm/java-17-openjdk-amd64. Verified test VM OpenJDK 17.0.21.1 with 512 MiB maximum heap. Keep velocityNative, velocityHost and VELOCITY_BENCH=1. Add the following filters before --rerun, omit the macro task and assemble debug separately when packaging.

```sh
--tests '*UpdateFailureTest' --tests '*Anilist*Test' --tests '*Extension*Test' \
--tests '*DownloadWorkerLifetimeTest' --tests '*BoundedImageResponseTest' \
--tests '*EpisodeDiscoveryIndependenceTest' --tests '*FeedbackTest'
```

* First V8D focus at 22c1f37ff passed five. It allowed a cancelled loader to remain Loading. Follow-up f216b94bf corrected the assertion and behavior. The first mixed run compiled the worker and media changes before the cache fix. XML recorded 486 passes in 66 suites, zero failures, errors or skips. Its APK is superseded. Do not add overlapping runs.
* V8 domain run passed 160 across 16 suites, zero failures or skips. Filters were VelocityBenchmarkTest, Unified, DomainTest, RecommendationQualityEvaluatorTest, Viewing and Franchise as in the [V5 selection](STAGE_V5_HANDOFF.md). The console log and generated exchange establish this run. Later XML subsets are not added. No V8 domain changes.
* From ytie run `.venv/bin/python -m unittest discover` and `.venv/bin/python unified.py "$YTIE_UNIFIED"` using the fresh domain export. Eight tests passed and 40 of 40 exchanges matched. From native run `cargo test --offline --locked --release --all-targets`. Six passed including the example. Zero failures or skips in either. [Strict migration check](V8_PERSISTENCE_AND_PRIVACY_REPORT.md) passed.
* No backend or server contract changes. V6 isolated backend evidence is historical. No hosted, device, instrumentation or minified results. See [startup](STARTUP_AND_ANR_REMEDIATION_REPORT.md), [faults](V8_STRESS_AND_FAULT_INJECTION_REPORT.md) and [timing](INTERMITTENT_TEST_INVESTIGATION.md).
