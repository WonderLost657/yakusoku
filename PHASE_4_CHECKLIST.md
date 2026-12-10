# Phase 4 checklist

- [x] Audit repository, Phase 1F–3 handoffs, Account design and existing auth/sync paths.
- [x] Record account authority and draft the versioned data contract.
- [x] Enforce backend ownership and local account isolation. Backend principal binding and cross-account rejection pass in `test_account_sync_auth.py`; frozen profile slots and auth transitions pass `LocalProfileStoreTest` and `AuthManagerTest`.
- [x] Implement durable incremental journal, outbox, conflict resolution and retry. SQLite outbox, revision cursors, generation fences and idempotent operation IDs pass `AccountSyncStoreTest`.
- [x] Map library, categories, progress, feedback, settings and retained observations. Typed adapters exist for library, categories, memberships, episode progress, legacy history and portable settings.
- [x] Wire independent private consent, erasure, retention and stale-device protection. `FirebaseAccountSyncPolicy` gates each category separately; cloud erase queues and fences pending operations.
- [ ] Restore enabled categories with interruption and missing-source recovery. Adapters and unit paths are implemented; a real two-device restore has not been run.
- [x] Reconstruct YTIE from imported observations, preserve derived invalidation and ML gate. Typed session/timeline projections rebuild in one transaction under `history` + `timeline` consent; `YtieSessionSyncProjectionTest` passes. On-device replay remains part of the two-device check above.
- [x] Integrate Account controls into the existing Cinematic Noir screen. Journal enable/disable, history confirmation, unmetered-only scheduling and cloud erase sit in the existing Account screen.
- [x] Correct exact Phase 3 date-boundary timing without estimating legacy activity. `ViewingMetricsTest` passes five cases including half-open UTC bounds across a timezone date.
- [ ] Verify isolated access control, migrations and two-device round trips. Owner isolation and the additive `0003` migration are verified (SQLite slice plus PostgreSQL 16 `alembic upgrade head`); the two-device round trip is not verified.
- [x] Run regression checks and representative workload benchmarks. Focused Android suite: 64 tests. Backend slice: 13 tests. PostgreSQL concurrency case and 100,000-record restore benchmark completed.
- [ ] Capture native screenshots where available. No Android device or emulator was attached in this environment.
- [x] Assemble and verify signed ARM64 debug APK. See the report for the artifact path, signature and SHA-256.
- [x] Finish report, commit verified checkpoints and record deployment status. See [report](PHASE_4_REPORT.md) and [handoff](PHASE_4_HANDOFF.md).
