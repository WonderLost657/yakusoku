# V6I · Handoff

Use [stage report](STAGE_V6_REPORT.md) for checkpoint revisions. Last
backend change is 253b36ba2 including tests. Use [isolated reproduction](V6_PERFORMANCE_COMPARISON.md)
for PostgreSQL, pytest, wire and workload checks. Do not use hosted URLs
or real identities. From repository root run the Android host selection
and verify the retained artifact.

```sh
./gradlew --offline --no-parallel --max-workers=2 -PvelocityNative=true -PvelocityHost=true :app:testDebugUnitTest --tests '*AccountSyncStoreTest' --tests '*YtieSessionSyncProjectionTest' --tests '*LocalProfileStoreTest' --tests '*AccountRouteTest' --rerun
sha256sum app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
git diff --exit-code d0264ef1f HEAD -- app domain data native
```

Rollback code independently in reverse order E, D, C, B with matching
tests. No DDL or outbox reset. Preserve original revisions, digests and
erase generations. Recheck oversize, mixed replay, stale updates, owner
change and connection exhaustion after any rollback.

## Acceptance still required

Use [physical checklist](../design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md)
with disposable profiles and isolated infrastructure. Exercise old and
current clients offline, kill before send and after server commit, reopen
the outbox, cancel halfway through restore, switch A/guest/B, expire a
token, simulate 408/429/503 and lost network, retry and verify one change
per ID. Check disabled categories, incognito, retention, selective and
complete history removal, unrelated Library/settings and stale devices.
Verify no reading data leaves the device. Stop on leakage or resurrection.
Only after local acceptance and separate authorization follow the
[runbook](../design/cinematic-noir-evolution/PRODUCTION_DEPLOYMENT_RUNBOOK.md).
Keep #0027 open through genuine two-device verification.

## V7 preparation only

Prioritize #0052/#0056 startup ANR traces and #0112 alignment of the
six existing ELF libraries. Capture cold and warm Macrobenchmark runs,
main-thread blocking, initialization order, coroutine dispatch, memory
pressure, rendering and frame timing on 4 and 16 KiB hardware. Compare
Baseline Profiles and native dependency behavior in release-like builds.
Preserve local-first launch and retry behavior. V7 has not started.

Keep #0083, #0084, physical JNI and upgrade, minified execution, selector
visual and comprehensive native acceptance, genuine recommendation
quality, deferred feedback provenance, production and live sync open.
