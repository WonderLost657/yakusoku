# V1F · Decision gates

[V2 results](NATIVE_PARITY_AND_BENCHMARK_REPORT.md) cover a synthetic prototype only. All production gates below remain in force.

A host pass permits further investigation. Release needs current signed-candidate evidence. Record commit, SHA-256, device/OS, API, ABI, storage, battery, thermal state, compiler profile, fixture digest, cache state, permission state, failures, skips and raw local artifact references for every comparison. No real user history or new telemetry.

## Performance

Aspirations remain cold startup −30–50%, warm −20–40%, TasteRank 2–4×, TasteFusion 2–3×, behavioral processing 2–4×, catalogue 2–3×, statistics 1.5–3×, peak computation memory −20–40%, janky frames −50%. No target has been achieved by this audit.

- Start with [V1B protocol](PERFORMANCE_BASELINE.md). Run matched baseline and candidate in randomized alternating order on the same phone. Preserve the first call, warmups and all failures. At least five runs and 50 observations per condition, extend noisy cells before deciding. Report run medians, nearest-rank P95, dispersion and paired 95% bootstrap intervals resampling independent runs. Separate cold process, warm, first install, offline and cache conditions. Freeze fixture mix before comparing.
- For a substantial port require ≥20% reduction in median end-to-end latency versus best parity-preserving Kotlin control, including dispatch, both copies, JNI, conversion, validation, fallback cost and materialization. Measure both operation and user-visible path. Require confidence interval excluding zero improvement, no repeatable P95 regression, unchanged results and no startup/jank regression. Reject gains only at stress sizes when common pools regress. If inconclusive, keep Kotlin.
- Initial experiments target total cold catalogue refresh at 100/500 and stress at 1k/5k, including extraction. Track allocation bytes, peak combined heap/PSS and discarded jobs. At 5k the reference allocates 46.21 MB/op. A 20% churn reduction means ≤36.97 MB/op in the same host fixture, independent of the peak-memory goal. For fusion reduce no-change/full ratio below 0.5 on matched 200-title repeats while preserving forced rebuild equality. For statistics separately time unrestricted and 30-day ranges at 1M events. No narrower default to simulate speed.
- Preserve existing legacy cold <1000 ms, warm median <250 and P95 <500 ms. No averaging away failed invocations. Device budgets await first stable physical baseline. Track TTID, usable-state time, frames missing deadline divided by rendered frames, startup errors, energy per completed task, throttled time, build duration, ABI bytes and maintenance burden.
- A sub-20% exception needs documented substantial memory, safety or maintenance benefit, quantitative evidence or eliminated failure class, review of native risk and an explicit approval. No exceptions for semantic, privacy or reliability regressions.

## Stability and privacy

Minimum proposed repetitions per candidate. Use deterministic failure points and disposable identities. Record every failure before rerunning. Any repeatable release-blocking crash, app-side ANR, unapproved disclosure, stale owner write, data loss or unbounded leak blocks dependent work immediately.

|Exercise|Required outcome|
|---|---|
|50 cold and 50 warm launches per device, guest, restored, locked and offline coverage. Resolve every critical route in fresh graphs and twice after switch.|Zero unresolved crashes, ANRs, missing keys or unintended network dependency. Locked state stays locked. Record timeouts separately.|
|100 rapid mode changes including reversals, 20 rotations, 20 background/foreground cycles, 10 forced process recreations during load.|One active destination and input target, restored filter/Back, obsolete results discarded, jobs settle. No state transferred between owners.|
|20 A/guest/B switch cycles. Interrupt before and after every journal send, commit and acknowledgement. Replay duplicate, out-of-order and revoked operations.|No wrong profile, notification or export. No deletion resurrection, duplicate application or skipped cursor. Offline edits survive reopen. Verify live recovery and two-device convergence separately after authorization.|
|Clean and upgraded databases from supported historical fixtures, migration failure injection, backup, restore and reopen. Repeat three times per driver.|Strict parity, integrity and FK checks, unchanged progress, categories, history, memos, preferences, consent and correction provenance. #0108 must close.|
|Ten each offline, DNS failure, malformed payload, 401, 403, 429, 5xx, timeout and missing source. Interrupt work at every suspension under fake time.|No blocked navigation, infinite spinner, tight retry or auth downgrade. Respect cooldown, cancellation and category gates. Persistent fault becomes actionable after a finite declared retry budget. Preserve outbox.|
|50 player and reader open/close cycles, including PiP, source loss, decode failure, chapter retry, screen off and low memory. Capture descriptors, jobs and retained graphs after idle every ten.|No leaked activities, open streams or late native calls, no monotonically growing retained resources after warmup. Resume matches last committed checkpoint. No synthetic viewing or reading evidence.|
|Approved extension lifecycle and disabled/revoked restart. Incognito, transfer off/on, anime and reading consent independently, erase/export across profiles.|No untrusted execution, leaked locator or raw queries, reading upload or projected-profile upload. No inference from merely loaded pages.|
|Five clean and mixed-order regressions plus targeted race repetitions. Native variants add differential, malformed-input and missing-library runs.|No unresolved reproducible blockers. Investigate every intermittent failure and explain skips. Required coverage cannot be replaced by reruns.|

## UI and release

Use [V9 pass cases](UI_UX_REFINEMENT_BACKLOG.md), [physical checklist](../design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md) and [release issues](../design/cinematic-noir-evolution/RELEASE_ISSUES.md). Require phone and tablet evidence, orientation, font scaling, RTL, TalkBack and reduced motion. Preserve tokens, artwork legibility, target size, visible state, single-action routes and feedback. No visual sign-off from mocks. Require confirmed runtime D8 compatibility, signed upgrade, real recommendation-quality review with consent and authorized backend readiness. A pass describes tested scenarios only.

## V3 research and ranking

Require [shared fixture parity](TASTERANK_CROSS_LANGUAGE_PARITY.md) against current and original Kotlin for every change. Keep schema hash, exact decisions, stable ordering and attribution. Synthetic fixtures validate mechanics only. Reject a port on any unexplained ordering change, stale result, privacy failure or missing physical evidence. A host example is never an Android capability. Retain [learned gates](YTIE_MODEL_DEVELOPMENT_CONTRACT.md) and independent playback and reading consent.

## V4 refresh and media switching

Distinguish [same-instant hits](TASTEFUSION_INCREMENTAL_ARCHITECTURE.md) from later refreshes, edits and forced builds. Reject stale owner publication, failed-read substitution, partial checkpoints and differential drift. A host pass cannot authorize native acceleration. Verify the [floating selector](../../CINEMATIC_DUALITY_MOTION_SPEC.md) under resize, enlarged fonts, reversal, reduced motion and TalkBack on both phone and rail.

## V5 storage gates

Require ordered history page equality, nullable retained bounds, unchanged import semantics, duplicate replay, late-chunk rollback, profile-scoped observation, strict upgrade parity and reopen integrity. Keep the [host evidence](V5_DATA_INTEGRITY_REPORT.md) separate from physical acceptance. Block release on stale ownership, resurrection or missing checkpoints.

## V6 remote sync

Require [local integrity checks](V6_SECURITY_AND_SYNC_INTEGRITY_REPORT.md),
owner isolation, rollback and identical durable replay before comparing
performance. A retryable 503 must retain local work. Gate rollout on
physical acceptance, explicit authorization, target-runtime tail latency
and real two-device recovery. Local throughput cannot close #0027.

## V7 runtime checkpoint

Require [matched device batches](STAGE_V7_HANDOFF.md), usable content, per-state frame and memory evidence, upgrade integrity and shrunk device execution. Separate APK offsets, ELF headers and runtime compatibility. Host tests do not meet physical targets.

V8 requires [issue-specific evidence](V8_ROOT_CAUSE_REGISTER.md) and [candidate verification](STAGE_V8_HANDOFF.md). Do not combine overlapping host selections or substitute one JVM pass for Android, shrunk or two-device acceptance.
