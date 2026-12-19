# V7 operator handoff

Use [stage report](STAGE_V7_REPORT.md) for hashes and [comparison](V7_PERFORMANCE_COMPARISON.md) for evidence. Stop after V7. No publishing.

## Upgrade and controlled device

1. Back up through the app and verify restore on a disposable install. Save the old signed binary. Compare local SHA-256, certificate and package with the report. Stop on mismatch. Never uninstall to bypass upgrade checks. Use a dedicated test phone for benchmark and instrumentation tasks which can reinstall, reset compilation and kill processes.
2. On an authorized upgrade phone use adb install -r with the verified ARM64 APK. Compare profile, account, library counts, categories, progress, history, preferences and offline availability before and after restart. Keep personal data out of traces. Run historical schema and failure tests only on synthetic copies.
3. On disposable 4 and 16 KiB phones record model, build fingerprint, ABI, page size, refresh and animation scales, battery, charger, thermal status, free RAM, app SHA, variant, ART mode, locale, fixture hash, cache state and network shaping per run. Fix brightness and refresh, cool between pairs. Disable unrelated updates. Use English, default navigation and completed onboarding. Create a guest Anime Home fixture with 100 local titles per medium, fixed covers, a playable local clip and a multipage chapter. Keep identical sort, recents and progress. For remote-only Explore use the same authorized test source and recorded synthetic responses or label live network runs separately. Confirm scrollable content before measuring.
4. Compare 8466 with 8482 under debug only. For benchmark use identical V7 harness on fb8a4e74d and 9ef34687c production sources. Require an authorized isolated Firebase client for xyz.jmir.tachiyomi.mi.benchmark in the local benchmark variant configuration. Never substitute production credentials. Check non-debuggable profileable target, shrinking, version, signing, profile assets and dexopt state. Keep raw traces private.

## Commands from repository root

```sh
bt="$ANDROID_HOME/build-tools/35.0.1"
apk=app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
sha256sum "$apk"
"$bt/apksigner" verify --print-certs "$apk"
"$bt/zipalign" -c -P 16 4 "$apk"
adb shell getconf PAGE_SIZE
adb shell dumpsys thermalservice
adb shell dumpsys battery
./gradlew --offline --max-workers=2 -PvelocityNative=true :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=eu.kanade.tachiyomi.velocity.VelocityParityTest
./gradlew --offline --max-workers=2 -PvelocityNative=true :app:assembleBenchmark :macrobenchmark:assembleBenchmark
for test in ColdStartupBenchmark WarmStartupBenchmark HotStartupBenchmark HomeFrameBenchmark; do
  ./gradlew --offline --max-workers=2 -PvelocityNative=true :macrobenchmark:connectedBenchmarkAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=tachiyomi.macrobenchmark.$test
done
adb shell dumpsys package dexopt
```

Verify nonzero tests and save each run's JSON, XML and Perfetto traces before rerunning. Add -Pandroid.testInstrumentationRunnerArguments.yakusoku.requireBaselineProfile=true for required Partial after verifying profile packaging. Select BaselineProfileGenerator separately for rule collection. Do not merge its output until all destinations are verified. Check [JNI requirements](ANDROID_JNI_ACCEPTANCE_REPORT.md) in five fresh processes. For a shrunk test use matching app/test signatures and variant, verify mapping and target process first.

## Runtime protocol

* Repeat three batches of ten per state and variant. Alternate build order. Keep process-cold with disk cache distinct from clean-data first run. Warm recreates activity, hot resumes existing activity. Check trace process identity. Report per-batch median, nearest-rank P95, count, failures and exclusions. No mixing debug, benchmark, emulator or physical samples.
* Record TTID from StartupTimingMetric. Only report TTFD when a real fully-drawn event exists. Use synchronized screen capture and input trace separately for first populated, responsive Home. Check a successful tap and first responding frame. A splash or empty placeholder does not count.
* Start each manual route at restored Anime Home. Scroll three equal swipes from 75% to 25% height, then reverse. Repeat on Explore, Library, History, Statistics, Extensions and long Details. Open first fixed library title and return. Switch to Manga and repeat, then switch back. From You open Statistics, History, Personalization and Accounts separately. Measure tap to stable usable content. Verify scroll, search, filters, back and independent tabs. Inspect centered graphite/gold selector, phone and rail, RTL, reversal mid-animation and reduced motion.
* Measure play to first local video frame and read to first decoded page. Log source wait separately. Repeat with trusted extension, preferred stream, PiP, resume and gestures. Check [resource cycles](ANDROID_MEMORY_OPTIMIZATION_REPORT.md).
* For each journey use Perfetto FrameTimeline deadlines, CPU slices, main blocked intervals, GC and binder waits. Report missed frames over total and frame duration distribution. Sample adb shell dumpsys meminfo PACKAGE at matched boundaries, record highest sampled PSS separately from true peak. Run allocation and recomposition profiling separately. Compare worker idle versus active.
* Repeat cold offline, throttled, rotation, rapid tabs, foreground, OS process eviction, profile A/guest/B, auth switch, memory pressure and injected database/native failures only on disposable fixtures. Confirm no cross-profile writes, incognito recording, lost progress or duplicate sync. Stop and retain redacted diagnostics on ANR, crash, missing data, stale account or native failure.

## V8 intake only

First reproduce #0052/#0056 and resolve confirmed #0112 alignment and #0084 metadata warnings. Check #0109 cancellation, DI ordering, process recreation, offline recovery and retained player/reader resources. Preserve #0083 benchmark variability, #0027 sync retry tails, #0032, physical upgrade, selector, JNI, minification, comprehensive native, recommendation quality, feedback provenance, two-device and production gates. No V8 work started.
