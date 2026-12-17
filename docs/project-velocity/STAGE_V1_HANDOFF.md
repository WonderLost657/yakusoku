# V1 handoff · Stop point

V1 ends here. Start with the [report](STAGE_V1_REPORT.md) and [register](STABILITY_RISK_REGISTER.md). Local commits only. No approval to begin V2, repair production, deploy or push is implied by the audit.

## Before dependent changes

- Run `git status --short --branch` and `git log -6 --oneline`. Reference source `e31524955`, APK 8419 source `204363f8b`. Do not use older debug artifacts for timing.
- Reproduce #0108 via `python3 docs/design/cinematic-noir-evolution/check_upgrades.py`. Final assertion must remain strict. Test both omitted and bound defaults, old installations, backup, reader progress and reopen before any schema remedy. Prioritize verified crashes, privacy failures or data loss immediately.
- When reliable hardware exists follow [physical acceptance](../design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md) and [timing protocol](PERFORMANCE_BASELINE.md). Capture startup, main-executor work and usable Home before evaluation. Keep #0083 and #0084 open. No emulator recovery required.

## V2 only after authorization

1. Pin Rust, API 26 NDK linker and locked dependencies on a separate foundation checkpoint. Host unit and malformed-input tests first. Leave production Kotlin-only builds independent.
2. Build one ARM64 test library with [capability handshake and bounded batch](JNI_INTERFACE_DESIGN.md). Exercise deterministic round trip, disabled/missing library, bad ABI, cancellation, stale owner and invalid output. Prove symbolication. Expand across supported ABIs and verify minified packaging.
3. Re-run `VELOCITY_BENCH=1 ./gradlew --offline --max-workers=1 --no-parallel :domain:testDebugUnitTest --tests '*VelocityBenchmarkTest' --rerun`. Freeze [parity fixtures](KOTLIN_RUST_PARITY_CONTRACT.md). Measure packing and return overhead at small and large sizes. No production scoring, DB access, UI changes or backend acceleration in V2.
4. Save compiler versions, binary hashes, size and build deltas, all failures, matched timings and rollback proof. Stop for candidate review using the [matrix](MIGRATION_CANDIDATE_MATRIX.md) and [acceptance contract](VELOCITY_ACCEPTANCE_CONTRACT.md).
