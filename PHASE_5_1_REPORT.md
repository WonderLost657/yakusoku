# Phase 5.1 targeted closure

| Status | Result |
| --- | --- |
| Implementation | Complete for targeted defects. |
| Source-level verification | Complete for Phase 2 and 3 capabilities. [Parity inventory](PHASE_5_1_PARITY.md) |
| Automated verification | Three focused SQL-backed regressions passed. ARM64 debug APK built and verified. |
| Native verification | Earlier emulator captures cover selected screens. Final APK and populated-profile interaction remain pending. |
| Physical-device acceptance | Pending, including startup and the original ANR. [Device checklist](PHASE_5_1_CHECKLIST.md) |

## Preference clearing

Your Anime Taste clears global confirmation or rejection for one feature. It deactivates only active feature-wide rejection rows (`canonicalAnimeKey = "*"`). It removes the persisted merged watermark for the feature so TasteFusion can reconstruct it from any remaining title correction. Clear explicit preference in Content preferences removes the feature's Like, Dislike or Exclude. Writing an explicit polarity preserves inference corrections as well. Confirmed Reset feature choices combines the two clears and keeps title feedback and choices for other features. Bulk explicit clear preserves inference confirmations and rejection watermarks.

TasteFusion applies saved user rejections when behavioural recording is paused. This keeps a title rejection effective when clearing a newer global rejection. The profile publishes through its existing SQL repository and invalidates TasteRank through the production callback. Your Anime Taste also shows an empty state once a profile lookup returns no profile, including after a reset.

The integration regressions cover confirmation and bulk explicit clear, all three same-feature polarities, unrelated preferences and corrections, global versus title-scoped rows, older title watermark timestamps, paused recording, forced reconstruction, SQL driver reopen, profile revisions and the real TasteRank cache epoch. The production binding for that cache callback is in `AppModule`. This run verifies storage reopen in the test process. Device restart and interaction are on the checklist.

## Synchronization compatibility

`AndroidAccountSyncProjection` still captures and applies supported library, settings, session and timeline records. The wire contract reserves correction and derived snapshot entities, and the current Android projection does not stage TasteFusion feature choices or BehaviourSense correction records. They remain local. Settings such as stream choice, recommendation settings, recording and eligible session history use their existing projections. Supabase feedback continues through the separate feedback repository and job. No payload, schema, sync projection or backend update was required. This is a source contract inspection. A live account round trip was outside the targeted automated run.

## Bounded startup investigation

Retained Android 37 Play Store emulator host logs in `/tmp/{yakusoku-phase51,phase51-retry,phase51-final}-emulator.log` show cold-boot snapshot misses and emulator runtime warnings. They contain no Yakusoku thread dump or Perfetto trace. The earlier recorded offline run reported framework display at **17,068 ms** and **22,411 ms**. A third launch timed out after **25 s**. That run recorded `com.google.android.gms.persistent` ANRs and could not read the guest ANR files. The recorded results give first-display evidence only. Time to usable interface, background completion and warm-start timing remain unmeasured. `adb devices -l` found no attached device in this closure. Repeating the already unstable emulator setup would add limited evidence.

| Startup path | Source finding and profiling boundary |
| --- | --- |
| Application and dependency initialization | `App.onCreate` runs Injekt module registration, notification channels, theme setup, process observers and explicit account/feedback singleton resolution. Factories initialize when requested. Profile selection and first-use preferences can block on local data. The unset hardware bitmap threshold calls `GLUtil.DEVICE_TEXTURE_LIMIT`, which performs an EGL probe on the caller thread. These are main-thread candidates with no retained duration measurement. |
| DB open and migration | `AppModule` constructs manga and anime drivers with open-time PRAGMAs. SQLDelight handlers dispatch query execution to I/O. This includes queries that first touch the DB through those handlers. The application migration job uses I/O; `MainActivity` gates database-dependent composition on its result. Slice application migration and SQLite schema open separately in a first-launch or upgrade trace. |
| Synchronous disk and account restoration | `LocalProfileStore` reads active-slot preferences at startup. Resolving `AuthManager` synchronously restores cached Firebase or Supabase identity and may read and decrypt cached tokens via AndroidKeyStore. Network refresh uses the auth I/O scope. The activity can display a profile gate while restoration continues. Cold guest timings cannot characterize signed-in restoration. |
| Workers and contention | Application/account observers enqueue WorkManager jobs. Foreground schedules feedback, ContentSense, BehaviourSense and TasteFusion work. Jobs run off the main thread and can still compete for CPU or database I/O. Compare their start and end times with app main-thread scheduling in a trace. |
| YTIE reconstruction | Foreground synchronously updates in-memory state under `sessionLock`. Prior unclean-session recovery and persistence run in the engine's I/O scope. Episode timeline reconstruction is driven by playback/session processing. No retained stack indicates the lock or recovery blocked first display. |
| Analytics | Statistics loads overview, activity preview and genres only after opening its destination. Reads and processing use I/O/Default contexts. Home can load its own recommendations and library content during startup. No trace attributes main-thread delay to either path. |
| First frame versus readiness | `MainActivity` uses an existing 500 ms minimum and 5 s maximum splash retention after activity setup. A first frame can contain loading, onboarding or the account gate. The splash cap does not bound application initialization or total startup. Measure responsiveness separately from `am start -W`. |

No app-side startup bottleneck was demonstrated. No startup code changed. The original Yakusoku ANR remains open. On a physical device, use a settled baseline with three cold and three warm starts. Existing `StartupBenchmark` supplies startup/frame timing and traces for the benchmark build. For the delivered debug APK, the device checklist describes the bounded launch check. On a reproduced stall, collect System Trace and the app ANR stack. Time local identity restore, DB open/migration, first usable navigation and observable worker completion separately. Background jobs are independent, so record completion per job when observable.

## Build and prior evidence

- Base commit `819d60c2f`. Closure used focused `:app:testDebugUnitTest` selectors for `TasteFusionIntegrationAndBenchmarkTest`, then `:app:assembleDebug` in the same Gradle invocation. Three tests passed with zero failures or skips.
- The ARM64 APK and its checksum are listed in the [handoff](PHASE_5_1_HANDOFF.md). `apksigner` verified the Android Debug certificate and `aapt` confirmed `arm64-v8a`.
- The earlier Phase 5.1 run passed 43 targeted tests. Existing captures in [docs/ytie/phase-5-1](docs/ytie/phase-5-1/) cover Statistics overview and habits, Personalization overview, Content preferences, Advanced and privacy and an empty taste profile. Those earlier captures do not cover this build, populated evidence, the accessibility matrix or every detail destination.
