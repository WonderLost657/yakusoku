# V2 handoff · Stop before V3

Read the [V2 report](STAGE_V2_REPORT.md), [build guide](NATIVE_BUILD_AND_TOOLCHAIN.md), [measurements](NATIVE_PARITY_AND_BENCHMARK_REPORT.md) and [release register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md). Local commits only. Reproduce the schema check from the repository root with full Git history. Keep the production Kotlin path authoritative. Neither V3 nor V4 has started.

## Physical acceptance still required

Only a stopped API 37 virtual phone was listed. No physical target was attached. No emulator recovery, install, launch, data reset or live account operation was attempted.

1. Use an authorized disposable ARM64 test phone or test profile with no real data. Record OS, API, ABI, page size, free disk, thermal condition and battery. Repeat on 4 KiB and 16 KiB hardware. Cover API 26 with Requery and API 30+ debug with Framework. Use a minified candidate with the production driver as a separate gate. Never downgrade or clear a live profile.
2. Verify the candidate SHA and both signer digests against the [report](STAGE_V2_REPORT.md). On a dedicated fixture device install the retained 8419 ARM64 baseline first. Seed a synthetic favorite, category assignment, tracker, chapter, history, nonzero progress and empty and nonempty JSON memos. Record IDs, values, backup, profile and counts. Test both fresh schema 34 and an upgraded 34 derived from 33. Exercise a large library and low-space recovery separately on disposable copies.
3. Install the signed candidate with `adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`. Stop on certificate mismatch. Do not uninstall to bypass it. Check cold and warm starts, usable Home, ANR traces and retained state after process restart. Confirm schema 35, identical IDs, favorites, categories, progress, memo bytes and history. Check integrity_check, foreign_key_check and backup restore on synthetic copies. Repeat on a clean test profile.
4. Use an isolated device for instrumentation. The runner can reinstall the target. From the recorded source run the following with one authorized device connected.

```sh
./gradlew --offline --max-workers=2 -PvelocityNative=true :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=eu.kanade.tachiyomi.velocity.VelocityParityTest
```

Require a nonzero executed test count, handshake 1/1, exact parity, malformed input rejection and timing output. Capture instrumentation stdout or filtered logcat for `velocity` sample lines without private data. Repeat at least five cold processes with matched Kotlin runs. Record peak PSS and GC, thermal drift, long frames, JNI latency and cancellation. Repeat on each supported ABI and verify the minified keep rule on hardware. Check the disabled build with both properties absent. Native failure must not change Kotlin output. No production action invokes the experiment.
5. Exercise phone and rail media switching, rapid reversal, retained tabs, account and Firebase settings, profile isolation, recording off, incognito, deletion and corrections. Use approved fixtures for extension trust, catalogue search, adaptive source selection, anime MPV playback and resume, manga reader decode and resume. Follow the [existing checklist](../design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md). Stop release on missing content, stale state, ANR, crash, privacy regression or native load failure.
6. Preserve #0052, #0056, #0083 and #0084. Monitor #0101. Keep #0102–0106 and #0109, recovery, deployment, cross-device sync, feedback provenance and recommendation quality gates separate. Schema parity alone cannot clear any of these.

## Next decision, only after authorization

Instrument common 100–240 item refreshes before committing to a port. Compare exact ordered results and complete latency for cold, repeated and partially changed catalogues. First validate and normalize inputs once. Measure reuse of immutable prepared features keyed by content digest, taxonomy and algorithm revision, with profile and privacy invalidation at the coordinator. Do not cache mutable service objects or bypass correction and deletion checks.

Prepare candidate keys and channels, deduplicate with the existing richer-metadata/library replacement and stable encounter order, then apply context filtering in the existing eligibility order. Do not move an exclusion before duplicate replacement without differential proof. Only then test statistical scoring, diversity and final tie-breaking together. Keep all canonical identity and Unicode logic in Kotlin until separately proven. Compare the best Kotlin reuse control against a coarser batch. Require V1's whole-path median reduction of at least 20%, confidence interval excluding zero improvement, no repeatable P95 regression and every parity and device gate.

For V4 preserve the V1 host finding of about 321 ms on TasteFusion no-change processing. Investigate revision correctness and same-count edits (#0103), avoid unnecessary reads and rebuilds first, then profile necessary work. No rollout or further stage is approved by this handoff.
