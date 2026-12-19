# V5 handoff

Use [the stage report](STAGE_V5_REPORT.md) for source, artifact and results. Stop after V5. All changes are local.

## Reproduce on the host

Run from repository root with V4's offline toolchain. Keep XML before another invocation replaces it. Use a temporary directory for synthetic output. Run each measurement separately for cleaner timing. Shared host results can vary.

1. Run `python3 ytie/storage.py`. It runs the strict migration script, then compares V4 SQL with current SQL. Git history is required. See [comparison](V5_PERFORMANCE_COMPARISON.md).
2. Use [V4 reproduction commands](STAGE_V4_HANDOFF.md#reproduce) for Rust, domain, Python and app. Add `--tests '*Viewing*Test' --tests '*Franchise*Test'` to the domain selection. Save domain XML before compare.py. Add `--tests '*Viewing*Test' --tests '*Statistics*Test' --tests '*History*Test' --tests '*Identity*Test' --tests '*YtieSessionSyncProjectionTest' --tests '*YtiePerformanceBenchmarkTest'` to the app selection. Preserve test thresholds. Remove assembleDebug for verification without packaging.
3. Run `python3 ytie/event_compare.py` after saving app XML. It cleans and recompiles only app unit test Kotlin with injected test sources. Inspect WRITE lines in EventComparisonTest XML. Version 0 is historical. Version 1 is current. For isolated identity comparisons run the V4 app command with only `--tests '*VelocityIdentityTest'` and no assembly or AndroidTest task. Compare MATCH lines for 8c1638cad with the reflective test file from bf1503737 and the final source. Last columns give ns and thread bytes.
4. For APK reproduction use the source revision from the report and V4 packaging flags. Verify against 8457 with build-tools 35.0.1, unzip, SHA-256 and ELF inspection per V4. No need to rebuild for reports.

## Physical acceptance outstanding

Only stopped Medium_Phone_API_37.0 listed. Use the [V2 instrumentation procedure](STAGE_V2_HANDOFF.md) and [V3 upgrade matrix](STAGE_V3_HANDOFF.md) with authorized disposable ARM64 fixtures. Include signed V4, both historical manga layouts, 4 and 16 KiB devices, restart, integrity_check, foreign_key_check, memo/category and progress comparison. Repeat on minified builds. Run VelocityParityTest and forced fallback separately. Record startup, ANR traces, allocations, peak RSS, frame times and query traces during concurrent settings, retention, Library, history paging, statistics and refresh. Check owner changes, correction, deletion and process death while work is queued. Verify Home, Explore, Schedule, Updates, extension trust, settings, playback, reading, account screens and selector phone/rail screenshots with accessibility settings from V4. Stop on privacy, crash, ANR or data loss.

## Rollback and next-stage notes

Revert F before B. C, D and E can be reverted independently. No schema rollback. Preserve V3 and V4 fixes. Re-run the relevant focused and mixed suites.

V6 remains unstarted. Use [V1 backend findings](PYTHON_BACKEND_OPTIMIZATION_PLAN.md) to compare legacy sync per-key reads with bounded prefetch under identical locks. Inspect PostgreSQL owner/category/revision plans and cursor lookahead. Measure 1–200 operation batches, commit time, JSON validation and serialization, pool wait, per-process connection limits, scheduler contention, CPU and RSS. Preserve journal idempotency, lost acknowledgements, erasure and authentication boundaries. No backend or deployment change here.
