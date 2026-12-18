# Project Velocity V3

Started from clean main 10b6603fc. Keep statistical Kotlin authoritative. No changes to screens, account backend, sync, schema, device runtime dependencies or learned activation. No V4 work or push.

|Checkpoint|Result|
|---|---|
|V3A 773ad5ce1|[Locked workspace](PYTHON_YTIE_ARCHITECTURE.md) and additional V1 control size.|
|V3B e8258c6ff|[Kotlin preparation and incremental diversity](CATALOGUE_OPTIMIZATION_REPORT.md).|
|V3C 53e473867|[Python reference](TASTERANK_PYTHON_REFERENCE.md) and [versioned exchange](YTIE_SHARED_CONTRACTS.md).|
|V3D 73f2b84f0|[Model development](YTIE_MODEL_DEVELOPMENT_CONTRACT.md) and [deployment strategy](YTIE_MODEL_DEPLOYMENT_STRATEGY.md).|
|V3E 930a6e1e3|Reject stale event and checkpoint writes at IO entry.|
|V3F 563c71d70|[Differential replay](TASTERANK_CROSS_LANGUAGE_PARITY.md) and host-only Rust MMR.|
|V3G|Expanded host evaluation, [performance](V3_PERFORMANCE_COMPARISON.md), artifact verification and [handoff](STAGE_V3_HANDOFF.md).|

## Verification

- Initial combined app run had 133 passes, one failure and zero skips. YtieEngineAndStorageTest line 711 found one event after recording was disabled. The worker checked consent before dispatch. It now checks the deletion epoch and recording again on IO entry and checks the epoch inside the retry lock. A deterministic test holds dispatched work across disable and re-enable. Both tests passed in the final run. This does not revoke a transaction already executing. Keep physical stress tests open.
- Final combined app selection passed 135/135 across 22 suites, including Home, Explore, media selection, account and profile isolation, refresh cancellation, storage, deletion, recommendations, explanations, cache rollback, native parity and fallback. Android test Kotlin compiled. V2 host sparse JNI at 240 rows measured 0.214 ms Kotlin and 0.425 ms native including conversion. No V3 APK native activation.
- The separate host comparison passed 8/8 with no skips. Five timed forks plus three replay tests checked the original and experimental paths, mixed metadata and direct inference. See [measurements](V3_PERFORMANCE_COMPARISON.md).
- Domain regression passed 74/74, including evaluator, fusion, ContentSense, BehaviourSense, statistical, reading and benchmark tests. Python passed 4/4 test methods including the 24 cases. Rust release passed 6/6 including two host MMR tests. Zero skips in these final selections. Earlier targeted runs and #0083 repeats overlap. Do not sum runs. Strict schema checker passed through manga 35. #0108 remains closed.
- Development corrections included the JSON Float decoder (#0113), limiting the Rust export lint allowance to one host JNI symbol (#0115), and cleaning the domain test compile output before repeated temporary comparisons (#0116). No thresholds or existing assertions were weakened.

## Signed ARM64 debug candidate

[APK](../../app/build/outputs/apk/debug/app-arm64-v8a-debug.apk) is a local build output. Source `563c71d7078dc76e22c3d3cd98fcca1814f2082a`. Later changes affect research tests, documentation and memory only. BuildConfig and DEX contain 563c71d70. aapt reports xyz.jmir.tachiyomi.mi.dev, version 0.18.2.1-8443, code 132, minimum API 26, only arm64-v8a.

- 100,854,722 bytes, delta 0 bytes against retained 8436. SHA-256 `ebf4404ec8aa99d835dcfcbafc7650b7aab689329c7f2f3f7da748e21998f0cd`.
- apksigner verified v2, Android Debug certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`, same as V2. ZIP CRC, unique paths and zipalign -c -P 16 -v 4 passed.
- All 22 AArch64 libraries are byte-identical to V2. readelf found only packaged or platform DT_NEEDED names. libyakusoku_core.so needs libc.so and libdl.so and has 16 KiB LOAD alignment. No Python sources, fixtures, HostMmr or benchmark library in the package.
- #0112 remains open for 4 KiB LOAD alignment in libarchive-jni, libffmpegkit, libffmpegkit_abidetect, libimagedecoder, libquickjs and libsqlite3x. ZIP alignment alone cannot clear it. #0084 D8 Kotlin metadata warnings recurred.

Only host engineering evidence is available. Preserve startup ANRs #0052/#0056, #0083, #0084, #0112, physical JNI and upgrade, minified runtime, broader native acceptance, recovery, real quality, feedback provenance, cross-device sync and deployment gates. See [release register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md).
