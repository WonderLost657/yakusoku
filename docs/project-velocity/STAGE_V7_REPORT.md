# Project Velocity V7

Started at clean fb8a4e74d. Local work only. No push, distribution, service change, telemetry, new ranking path or V8 implementation. [Runtime audit](V7_ANDROID_RUNTIME_AUDIT.md) links the individual reports. [Handoff](STAGE_V7_HANDOFF.md) defines outstanding acceptance.

|Checkpoint|Result|
|---|---|
|A 5fbe02e45|Home scroll and media round-trip frame metrics with existing Macrobenchmark|
|B 89be7202d|Reuse process identity and lifecycle, remove two explicit main executor DB resolutions|
|C 88fe1ea08|Process-owned background widget setup|
|D 5afbd68e4|Project IDs before combining, propagate cancellation|
|E 9ef34687c|Draw selected underline at animated width inside fixed bounds|
|F 98bb5be1c|Profile generator navigation and D8 investigation|
|G 1dc0320c5|Four-ABI native inventory and runtime gates|
|H 2b3f3c326|[Comparison and reproduction](V7_PERFORMANCE_COMPARISON.md)|
|I|Debug verification and [device procedure](STAGE_V7_HANDOFF.md)|

## Signed local candidate

Source 9ef34687c7be0d9a7056002ab36f24a4ad2e3d3f. Later changes affect only the benchmark harness, host tools, documentation and memory. Debug DEX includes 9ef34687c and both new widget map collectors. Build with JDK 17, NDK 27.1.12297006 and `./gradlew --offline --no-parallel --max-workers=2 -PvelocityNative=true :app:assembleDebug` at that source. Recorded build also enabled velocityHost for tests and continued assembly after the test worker crash.

* app/build/outputs/apk/debug/app-arm64-v8a-debug.apk, xyz.jmir.tachiyomi.mi.dev, 0.18.2.1-8482, code 132, ARM64 only. 100,854,722 bytes, zero size delta against V5 8466.
* SHA-256 acaf4bc81df4c1baecc5d687f2108aa77b825a908232a68a13f75df45da049f4.
* Build Tools 35.0.1 aapt and apksigner verified one Android Debug v2 signer. Certificate SHA-256 62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee matches 8466.
* unzip -t and zipalign -c -P 16 4 passed. All 22 ARM64 native files matched 8466 byte for byte. [Six ELF exceptions](ANDROID_16K_COMPATIBILITY_REPORT.md) remain. ProfileInstaller present, no debug dexopt assets. No macro package, HomeFrameBenchmark, WidgetComparisonKt or VelocityParityTest in DEX. No JSONL, Python, CSV, SQLite or DB fixture files found. No new credentials or private data added.

## Verification

Fresh domain selection passed 160 tests. Rust release passed 6 including example tests. Python unittest passed 8. All 40 unified exchanges matched. Strict upgrade checks passed with 126 anime and 26 manga schema objects. Android instrumentation source and the standalone Macrobenchmark Kotlin sources compiled. Backend unchanged. No V6 backend or historical host comparison counts added.

First app selection on Temurin 17.0.14+7 printed 218 passes before SIGSEGV in libjvm Node::uncast on C2 CompilerThread1 compiling Robolectric SQLiteStatement.executeUpdateDelete. The catalogue latency case was interrupted. Gradle reported failure. Do not add partial counts to the subsequent union or classify the crash as an Android ANR. Keep #0127 and #0083 separate.

The expanded union on OpenJDK 17.0.21 passed 311 tests across 49 XML suites with zero failures, errors or skips. This includes cold Compose palette startup, account routing, auth, profile isolation, caches, SQL, intelligence, sync, Home cancellation, selector retargeting, reduced motion, reader logic, player controls, host JNI and unchanged catalogue latency limits. Player controls do not exercise a real MPV surface. No host test establishes real Application startup, widget provider delivery, memory pressure, process recovery or frame performance.

Minified attempt at 2b3f3c326 stopped at processBenchmarkGoogleServices (#0128). No matching benchmark client. No minified APK or R8 runtime evidence. Preserve #0084. No connected phone and the emulator agent failed twice. **Android performance and release acceptance remain incomplete.** See [device gates](STAGE_V7_HANDOFF.md). No Android-wide improvement claimed.
