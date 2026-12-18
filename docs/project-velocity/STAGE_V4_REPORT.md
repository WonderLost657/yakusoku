# Project Velocity V4

Started from clean main c48d3d146. All work is local. Statistical Kotlin remains authoritative. No native migration, Python runtime, schema change, learned activation, new data collection, remote work or V5 implementation.

|Checkpoint|Result|
|---|---|
|A 740d8c686|[Processing audit and baseline](V4_INTELLIGENCE_PROCESSING_AUDIT.md). The unchanged workload already skipped reconstruction.|
|B 951c4f9bc|[Same-instant eligibility](TASTEFUSION_INCREMENTAL_ARCHITECTURE.md) and [reconstruction results](TASTEFUSION_OPTIMIZATION_REPORT.md).|
|C 1fe0fd6d8|[ContentSense](CONTENTSENSE_OPTIMIZATION_REPORT.md) uses existing canonical keys.|
|D ccbae18a3|[BehaviourSense](BEHAVIOURSENSE_OPTIMIZATION_REPORT.md) avoids intermediate reading pairs and decoder sets.|
|E ed2c608f7|[Python scope](PYTHON_UNIFIED_INTELLIGENCE_REFERENCE.md) and [parity](UNIFIED_INTELLIGENCE_PARITY_REPORT.md).|
|F 90d9678ff|[Host comparison](V4_PERFORMANCE_COMPARISON.md). Lower allocations, mixed latency. No justified new JNI candidate.|
|G ca4913c50, 1d0b8286c, 1f8172dd1|[Stability and privacy](V4_STABILITY_AND_PRIVACY_REPORT.md). Atomic analysis, stale owner rejection, feedback identity and expanded tests.|
|G.1 a862f6c2b|[Floating selector](../../CINEMATIC_DUALITY_MOTION_SPEC.md). Centered content width, equal minimum 108 × 48 dp phone targets, 4 dp inset, no background strip. Preserve vertical rail, RTL and existing interruptible transition. No new state or navigation owner.|
|H 3be691df1|Handle absent titles explicitly and reuse event, session and timeline inputs in BehaviourSense. [Handoff and commands](STAGE_V4_HANDOFF.md).|

## Signed ARM64 debug APK

[Final local APK](../../app/build/outputs/apk/debug/app-arm64-v8a-debug.apk) at `49795cb6f37de417d2b2e409fe2e2c59f7e6a1f4`. The last production change blocks late manga provider writes after disposal. Subsequent changes affect only tests, documentation and memory.

- aapt verified xyz.jmir.tachiyomi.mi.dev, version 0.18.2.1-8457, code 132, minimum API 26, arm64-v8a only. The DEX contains 49795cb6f.
- 100,854,722 bytes. Difference from V3 8443 is 0 bytes. SHA-256 `7e832229913bf64c0e920a70d258b3439cb2e3ddf2ff03d271573cbe902d238f`.
- apksigner verified v2 with Android Debug certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`. ZIP CRC, unique paths and zipalign -c -P 16 -v 4 passed.
- All 22 AArch64 ELF entries match 8443 byte-for-byte. Dynamic dependencies resolve by packaged libraries or platform names. No Python sources, bytecode, wheels or JSONL fixtures. No new native payload.
- ZIP alignment does not fix #0112. NDK readelf found sub-16 KiB LOAD alignment in archive-jni, ffmpegkit, ffmpegkit_abidetect, imagedecoder, quickjs and sqlite3x. #0084 D8 warnings recurred during V4.

## Verification history

The first domain selection passed 76 tests. Original and optimized Kotlin exchanges matched byte-for-byte. Eight Python test methods and 40 unified cases passed, including 100 shuffled duplicate checks. The V3 test generator initially collided with the added benchmark. After isolating the probe, all eight comparison tests passed including five JVM forks. Six Rust tests passed with formatting and clippy. Strict SQLite checks passed through anime 148 and manga 35. No migration or change to #0108.

Baseline integration passed 16/16 and an early optimized selection passed 19/19. The first resize test compile used an unavailable DpRect width property. Edge subtraction fixed it. The next focused run passed 16 of 23, including all four selector checks. Seven tests exposed a required lookup for an optional local title after failure suppression was removed. A nullable SQL lookup now distinguishes absence from errors. All these selections overlap. Never add their counts.

## Acceptance limits

No physical hardware was available. Native screenshots, TalkBack and motion quality, application startup, Android JNI, upgrade, minified runtime, recovery and real recommendation quality remain unverified. Keep #0052/#0056, #0083, #0084, #0112, #0032, sync, deployment and broader native acceptance open. See [release register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md). Host synthetic evidence gives no recommendation-quality or device-speed claim.

## Initial V4H candidate and mixed-run failures

Initial APK 8456 at 3be691df1 was superseded after the repeat exposed a disposal race.

Android test Kotlin compiled and assembleDebug completed under --continue. The combined invocation exited unsuccessfully because one app test failed. Across 28 suites, 163 passed, one failed, zero skipped. RecommendationCatalogScaleTest measured 687.826516 ms warm P95 at N=29 against the unchanged <500 ms assertion (#0083). All seven earlier missing-title failures passed. The 604-row same-instant check took 0.199 ms median and 0.589 ms P95. Standard elapsed-time refreshes rebuild. [Detailed measurements](V4_PERFORMANCE_COMPARISON.md) include regressions.

The unchanged catalogue test passed in isolation at 22.937 ms warm P95 for N=29. This does not resolve #0083. A fresh domain rerun at 3be691df1 passed 76/76 with zero skips. The final synthetic file matched the original SHA-256 and the independent replay passed 40/40. Python passed 8/8 again.

The second 164-test run at 3be691df1 passed the catalogue benchmark (N=29 warm P95 30.307 ms), but finished with 163 passed, one failure and no skips. MangaAdaptiveSourceSelectionTest found a late URL write after disposal (#0121). The original mixed run had passed that test. The resulting production change required a new signed APK.

## Final candidate checks

The 8457 build compiled instrumentation and assembled successfully under --continue. Its mixed tests passed 163/164 with no skips, including #0121 and the unchanged catalogue benchmark. MangaExploreModelTest timed out waiting for the initial request at line 44. The test now drains the Robolectric main looper for that wait, matching the two subsequent waits without extending 5,000 ms or changing expected calls or rows.

Final mixed app rerun passed 164/164 across 28 suites with zero failures or skips. This includes MangaExploreModelTest, rapid disposal, the V3 consent race, four selector tests and independent destination restoration. The unchanged N=29 catalogue warm P95 was 57.131 ms. Keep #0083 open. The test-only correction did not change the verified APK digest.
