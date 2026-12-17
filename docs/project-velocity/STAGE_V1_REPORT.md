# Project Velocity · V1 engineering audit

**Audit complete. Release acceptance remains open.** Starting main `e31524955` was clean. Production source matches [8419](../../PATCH_02_REPORT.md) at `204363f8b`. User confirmation supersedes the [Patch 02 hold](../../PATCH_02_HANDOFF.md) for reported manga issues, account entry and switching. [Historical M5 readiness](../design/cinematic-noir-evolution/RELEASE_READINESS_REPORT.md) is not the current binary. No new APK, shipping code, schema, deployment, push or production migration.

## Most consequential results

1. **Upgrade claim blocked.** The historical checker stopped before migration 33. Extending it preserves all existing checks and exposes #0108. Fresh and migrated schema 34 use different SQLite default storage classes for manga and chapter memo. Integrity and reopen cases pass. No observed loss. Resolve before dependent persistence work.
2. **Trace startup before choosing a language.** Heavy singleton resolution is posted to the main executor. #0052 and #0056 still need hardware evidence. No physical device listed. Current visual, frame, memory, energy, live account and media acceptance remain open.
3. **Reduce work before moving it.** At 5k synthetic manga candidates isolated host median was 60.298 ms including normalization and 19.686 ms for prebuilt rank. Normalization allocated 41.38 MB per call. The actual manga pool caps at 240. At 100 items full median was 7.600 ms. Validate common loads and allocation reuse first. Fusion no-change read cost and large all-time SQL scans warrant profiling before any port.
4. **Variability is real.** Legacy N=500 mixed P95 474.420 ms, isolated 61.845 ms. Neither clears the historical intermittent finding. Same thresholds remain.
5. **Keep FastAPI and PostgreSQL.** Disposable PostgreSQL 16.16 migrations and concurrency checks passed. Two synthetic cursor plans used existing indexes. Investigate per-item legacy reads under lock before adding infrastructure.
6. **Preserve accepted UI.** Six interaction findings prioritize filtered pagination and stale-page feedback. No new P0 verified. No current native visual sign-off.

## Evidence and checkpoints

|Checkpoint|Deliverables|Outcome|
|---|---|---|
|V1A · 1a5b0d0b3|[Inventory](VELOCITY_ARCHITECTURE_AUDIT.md)|13 modules, two profile DBs, 21 packaged ARM64 libraries, #0097 confirmed|
|V1B · 5642be3cc|[Measurements](PERFORMANCE_BASELINE.md), [bottlenecks](BOTTLENECK_REGISTER.md)|74 domain tests, 37 app tests, isolated kernel and legacy repeats passed. 39 deterministic probes across two runs. SQLite through 1M events.|
|V1C · 61964c2c4|[Stability](STABILITY_AUDIT.md), [risks](STABILITY_RISK_REGISTER.md)|82 focused app tests passed. Strict upgrade comparison failed #0108.|
|V1D · 6baa674b5|[Review](UI_UX_MICRO_REFINEMENT_AUDIT.md), [backlog](UI_UX_REFINEMENT_BACKLOG.md)|Source review, prior capture and native evidence requirements|
|V1E · 51ce8a508|[Rust](RUST_NATIVE_CORE_ARCHITECTURE.md), [JNI](JNI_INTERFACE_DESIGN.md), [matrix](MIGRATION_CANDIDATE_MATRIX.md), [parity](KOTLIN_RUST_PARITY_CONTRACT.md), [backend](PYTHON_BACKEND_OPTIMIZATION_PLAN.md)|15 local SQLite and 3 PostgreSQL tests passed. No shipping Rust candidate approved.|
|V1F|[Acceptance](VELOCITY_ACCEPTANCE_CONTRACT.md), [roadmap](VELOCITY_IMPLEMENTATION_ROADMAP.md), [handoff](STAGE_V1_HANDOFF.md), [release register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md)|Future work gated, V2 not started|

Test selections overlap. Never sum them as unique coverage or claim a full release regression. Prior reports for [personalization](../../PHASE_2_REPORT.md), [viewing](../../PHASE_3_REPORT.md), [sync design](../../PHASE_4_SYNC_ARCHITECTURE.md), [100k restore](../../PHASE_4_REPORT.md), [source selection](../../PHASE_5_REPORT.md) and [targeted closure](../../PHASE_5_1_REPORT.md) supply context. All new workload data was synthetic. Native peak memory, JNI cost, production throughput and actual recommendation quality remain unmeasured.
