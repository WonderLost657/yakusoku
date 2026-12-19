# V1F · Resumable roadmap

V2A–G progress and remaining device gates are tracked in [the V2 handoff](STAGE_V2_HANDOFF.md). The user authorized V3 engineering with V2 physical gates pending. [V3 handoff](STAGE_V3_HANDOFF.md) records the stop before V4.

Each checkpoint starts from a clean recorded baseline. Save the fixture, failing example, changes, evidence, unresolved gates, rollback and next command in the stage handoff. Separate diagnostic, implementation and acceptance commits. Stages below are proposed, not authorized by V1.

**Precedence.** Investigate #0108 before any dependent persistence work or upgrade acceptance. Triage #0102 and #0109 before media/worker optimization. Capture #0052/#0056 and D8 evidence as soon as hardware exists, independent of native sequencing. Escalate a reproducible critical failure to an immediate isolated repair with regression test. Do not wait for V8. Pull V7 measurement ahead of V3–V5 decisions. V6 is independent. Keep a rejected candidate in Kotlin.

|Stage|Checkpoints and prerequisites|Exit and rollback|
|---|---|---|
|V1 audit|A inventory, B benchmarks, C stability, D interaction review, E design, F contracts.|[Report](STAGE_V1_REPORT.md). No app changes.|
|V2 Rust Core Foundation|A pin toolchain and reproducible host tests. B ARM64 test-only ABI and bounded codec. C Kotlin reference adapter, capability check, failure injection and symbolication. D all advertised splits and minified parity smoke.|Pass [JNI](JNI_INTERFACE_DESIGN.md) validation, prove disabled/missing library path and measure empty, small and maximum round trips. No production algorithm. Revert generated-artifact wiring if packaging or overhead fails.|
|V3 Python YTIE and TasteRank|A locked research environment. B optimize Kotlin preparation. C statistical reference. D compact models. E host batch and privacy checks. F differential and timing. G regression and signed candidate.|[Host evidence](V3_PERFORMANCE_COMPARISON.md). Keep statistical Kotlin. No Android Python or learned activation.|
|V4 Unified Taste Intelligence Optimization|[V4 report](STAGE_V4_REPORT.md) covers same-instant reuse, transactional processing, Python references and the floating selector. Stop before V5.|Respect consent, suppression, correction and deletion before reuse. Require identical profiles and [existing gates](VELOCITY_ACCEPTANCE_CONTRACT.md) before any migration.|
|V5 Data Processing and Storage Optimization|[V5 report](STAGE_V5_REPORT.md) covers indexed history, storage snapshots, event transactions, matching and host comparisons.|Verify history windows, DST, watermarks, ties, no false match and stable memory. Prefer indexed SQL or Kotlin. Revert operation independently.|
|V6 Remote Backend Optimization|[V6 report](STAGE_V6_REPORT.md) covers measured legacy prefetch, journal replay, serialization and pool recovery. Live acceptance remains open.|[Backend plan](PYTHON_BACKEND_OPTIMIZATION_PLAN.md). Require equivalent cursor and conflict semantics under concurrency. Roll back code separately from reviewed schema changes. No automatic deployment.|
|V7 Android Runtime Optimization|A early physical trace and readiness marker. B isolate startup work. C rendering, decode, retained memory and cache. D worker scheduling and current Baseline Profile generation.|Paired release-like startup, memory and jank evidence with no lost focus, missing DI or stale results. Revert one deferral, cache or profile at a time.|
|V8 Application Stability Engineering|A verified urgent issues first. B root graph and migration fixtures. C cancellation, profile fences, provider faults and outbox recovery. D descriptor, decoder and long-session stress. E intermittent suite isolation.|[Stability gates](VELOCITY_ACCEPTANCE_CONTRACT.md). Preserve regressions, avoid suppression, back out failing path and keep release blocked.|
|V9 UI/UX Micro-Refinement|A reproduce current native findings. B fix confirmed P1 feedback and pagination. C P2 clarity, accessibility and supported P3. D check frame and navigation parity.|[Backlog](UI_UX_REFINEMENT_BACKLOG.md) per-item acceptance. Revert individual changes. No new visual system.|
|V10 Final Engineering Acceptance|A freeze sources and dependencies. B comprehensive regression, parity, security and upgrades. C signed release candidate and artifact verification. D physical stress, comparative metrics, recommendation review, live recovery and authorized staging/two-device checks.|Record exact SHA, signature, sizes, native symbols, evidence and rollback rehearsal. No release with open blocking gates. Production rollout needs separate authorization.|

Do not add manga cloud sync, learned serving, new collection, ads, downloads or new provider privileges in this programme.

## V7 runtime checkpoint

See [V7 report](STAGE_V7_REPORT.md) for local checkpoints and pending Android gates. [V8 intake](STAGE_V7_HANDOFF.md#v8-intake-only) is planning only.

[V8 engineering and open gates](STAGE_V8_REPORT.md) supersede the V7 intake list. Stop here. [V9 backlog](UI_UX_REFINEMENT_BACKLOG.md) is planning only.
