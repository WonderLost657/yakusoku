# Release checklist

Use [the review index](STAGE_H_HANDOFF.md) to find evidence. Check items only for the tested commit and environment.

## H1 — Reliability

- [x] Reproduce the incomplete schema and Continue Watching selector. Repair them without changing eligibility or production migrations.
- [x] Compare clean and upgraded schema, rows, indexes, foreign keys and integrity for the historical SQLite range.
- [x] Verify job completion before recovery assertions and wait for dequeued playback writes.
- [ ] Blocker #0052/#0056. Capture and investigate application-specific startup evidence and collect cold, warm, usable and worker timings.
- [ ] Compare installed upgrades and keystore-bound profile data on isolated hardware.

## H2 — Integration

- [x] Record unfiltered domain, app and backend results, including failures and skips. Keep targeted results separate.
- [ ] Exercise real MPV, authorized sources, offline resume, fallbacks and remembered variants on hardware.
- [ ] Confirm profile rebuild, report invalidation, history deletion and privacy exports with populated test data.

## H3 — Visual

- [ ] No confirmed current visual discrepancy from the historical captures. Review each retained route on the candidate and score only rendered evidence.
- [ ] Verify motion, interrupted input, Back, rail transitions, accessible focus, 48 dp effective targets and the large-font matrix.

## H4 — Security and performance

- [ ] Resolve #0083 under controlled load and review D8 warning #0084 before distribution.
- [x] Review auth, sync boundaries, private diagnostics, schema grants, artifact validation and historical benchmarks.
- [ ] Capture device frame times, memory, contention and startup with real workloads. Check private logs and uploads with consent off.
- [ ] Confirm hosted least privilege and compatible RPC definitions before canary traffic.

## H5 — Release

- [x] Build and verify the signed ARM64 debug APK. See [the fingerprint](RELEASE_READINESS_REPORT.md).
- [ ] Record device A and B results with exact candidate hash.
- [ ] Obtain separate authorization for backup, migration, deployment and recovery. Rehearse rollback and check old clients.
- [ ] Blocker #0027. Complete C on two devices, including YTIE replay, account changes and stale-device erasure.
- [ ] Require a separately authorized distribution-signed build before distribution.

Deferred #0032 concerns feedback provenance. Statistical ranking remains active. New model training, additional collection and redesign are outside Stage H.
