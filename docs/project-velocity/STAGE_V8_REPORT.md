# V8 application stability

**Release acceptance incomplete.** Started at clean bc1e47569. No push, deployment, live Firebase change, schema edit, new collection or V9 implementation. Kotlin and SQL remain authoritative. Python is a synthetic reference. Learned ranking remains disabled.

* A–B [triage](V8_STABILITY_TRIAGE.md), [root causes](V8_ROOT_CAUSE_REGISTER.md) and [startup analysis](STARTUP_AND_ANR_REMEDIATION_REPORT.md). No attributable ANR stack or new evidence justifying DI changes.
* C–D [worker cancellation](CONCURRENCY_AND_LIFECYCLE_STABILITY_REPORT.md), [player and reader ownership](PLAYER_AND_READER_STABILITY_REPORT.md) and [network cancellation](NETWORK_AND_SOURCE_RESILIENCE_REPORT.md).
* E–F [privacy and upgrades](V8_PERSISTENCE_AND_PRIVACY_REPORT.md), [Firebase and metadata](BENCHMARK_AND_MINIFICATION_REMEDIATION.md) and [native compatibility](V8_NATIVE_COMPATIBILITY_REPORT.md).
* G–H [catalogue volatility](INTERMITTENT_TEST_INVESTIGATION.md), [stress and injection](V8_STRESS_AND_FAULT_INJECTION_REPORT.md) and [regression results](V8_REGRESSION_REPORT.md).
* I [physical procedure and rollback](STAGE_V8_HANDOFF.md). Preserve #0052, #0056, #0083, #0084, #0112, #0127, #0128, #0027, #0032 and physical #0102. No physical speed, frame, memory, upgrade, selector, real JNI, minified, native, genuine quality, production or two-device acceptance.

Final host selection passed 487 app tests. Domain passed 160, Python eight and Rust six. All 40 synthetic unified exchanges matched. Strict schema checks passed. No physical Android device was available.

## Signed local candidate

[ARM64 debug APK](../../app/build/outputs/apk/debug/app-arm64-v8a-debug.apk) built at 897313028268d29cf65a44c5eaddf3267111d9c9. Last production edit debfa74ce. DEX contains 8973130, PlayerFileCopyKt, checkUpdateCancellation, getLoadMutex and MetadataCacheInterceptor. Later commits are documentation and memory only. Rebuild at the specified source with OpenJDK 17 and `./gradlew --offline --no-parallel --max-workers=2 -PvelocityNative=true -PvelocityHost=true :app:assembleDebug`.

* xyz.jmir.tachiyomi.mi.dev, 0.18.2.1-8494, version code 132. 100,854,722 bytes, same size as 8482. SHA-256 `23eb0d851187156f5d6ee8516aab4c73c510ea3e28f9a0a1fae5687f963d55ed`.
* Android Build Tools 35.0.1 aapt and apksigner confirmed arm64-v8a only and one Android Debug v2 signer. Certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee` matches verified V7. unzip -t and zipalign -c -P 16 4 passed.
* All 22 AArch64 files matched the retained V7 APK by path and bytes. readelf -W -h -l -d confirmed the same six undersized LOAD alignments. No native dependency changes. Final incremental build still logged 160 D8 rewrite warnings.
* No JSONL, Python, CSV, SQLite or DB fixture entries. No selected player, worker, reader, parity, widget comparison or frame benchmark test markers in DEX. No credential or dataset changes. No shrunk candidate generated.
