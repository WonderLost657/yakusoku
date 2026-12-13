# Release issue register

These issues carry into Stage H release readiness. Passing a rerun does not close an intermittent failure.

| Issue | Evidence | Status and acceptance |
|---|---|---|
| Yakusoku startup ANR (#0052, #0056) | Stage E API 37 x86_64 emulator reported `Process ... failed to complete startup`; the device helper could not recover. Cause is unconfirmed. Earlier Phase 5.1 captures lacked a Yakusoku ANR trace. | Open. Capture an app-specific trace on a physical device or reliable emulator and establish cause before release acceptance. |
| #0027, two-device sync | Isolated PostgreSQL and local test coverage only. | Open. Require [device C](PHYSICAL_DEVICE_ACCEPTANCE.md#c-after-authorized-deployment) with actual replay. |
| #0032, feedback provenance | Merged library or legacy feedback can become explicit. | Deferred. No provenance rewrite authorized. |
| Native acceptance | Earlier captures predate H. The only AVD was powered off following previous ANRs. | Block release until current visuals, adaptive layouts, TalkBack, motion, real MPV and upgrades pass. |
| Production | No hosted inspection, migration or rollout. | Require authorized backup, role verification, feedback function update and [canary](PRODUCTION_DEPLOYMENT_RUNBOOK.md). |

## Stage H findings

- #0061 resolved for test ordering. Join the startup job on both engines. Five application and five playback recovery repeats passed. See [H1](STAGE_H_REPORT.md) for historical evidence and limits.
- #0074 resolved. Baseline observed 0 instead of 40,000 ms when flush skipped an in-flight write. Five repeated checkpoint tests passed.
- #0069 and #0070 resolved. The TasteFusion test omitted migrations required by the later index. SavedLibraryUiTest queried a content description on a text button. Both failed on 1c54b6ead and passed after repair.
- #0071 and #0072 resolved. Backend tests now share the correct SQLite session and use a fixed recency reference.
- #0073 resolved for composed offscreen cards. Check real transition visibility and refreshed recommendation lists on device.
- #0075–#0079 resolved locally. Profile insertion supports client-only defaults. Production signing, probe errors, cache logs and request validation were hardened. Existing deployments still require rollout.
- #0080 resolved. BehaviourSense replay now includes historical dependencies. Migration and integration tests passed.
- #0081 resolved. Logout clears local identity immediately, holds Loading until remote logout completes and rejects a late edit. Final Guest state and empty storage verified.
- #0082 resolved locally. Removed identity values and raw exception messages from Firebase authentication logs.
- #0083 open. The legacy catalog Gradle benchmark missed its warm latency budget twice. Preserve thresholds and repeat on a quiet reference host. See [timing evidence](REGRESSION_RESULTS.md).
- #0084 open. D8 Kotlin metadata rewrite warnings during fresh debug packaging. Review toolchain compatibility and exercise runtime reflection and serialization before distribution.
