# V8 dispositions

Read with [priority, impact and reproduction](V8_STABILITY_TRIAGE.md). These statuses apply to the release issues and related Velocity findings. Previous local closures remain scoped to their original evidence.

|Issues|Engineering status and cause|Remaining acceptance|
|---|---|---|
|#0052, #0056|Not reproduced in V8, insufficient evidence for a shared app cause|[Startup stacks](STARTUP_AND_ANR_REMEDIATION_REPORT.md), both separately|
|#0102|Fixed in code, physical verification pending. Unclosed streams and detached setup|[MPV teardown and descriptors](PLAYER_AND_READER_STABILITY_REPORT.md)|
|#0109|Resolved for worker classification. Outer success and inner failure both consumed cancellation|Verify WorkManager notifications after stop|
|#0129, #0130|Resolved and verified for host loader ownership and retry|[Tests](V8_STRESS_AND_FAULT_INJECTION_REPORT.md), then native archive, rotation and process exit|
|#0131|Resolved and verified for the injected cache cancellation|[Cancellation and transport checks](NETWORK_AND_SOURCE_RESILIENCE_REPORT.md)|
|#0108, #0114, #0103|Previously verified within strict upgrade, IO-entry consent and exact reuse boundaries|[Physical upgrade and pending writes](V8_PERSISTENCE_AND_PRIVACY_REPORT.md)|
|#0083|Historical misses unresolved|[Independent and mixed timings](INTERMITTENT_TEST_INVESTIGATION.md)|
|#0127|Host C2 failure, not reproduced on replacement worker, insufficient evidence of upstream resolution|Reproduce on affected build with isolated compiler inputs|
|#0084, #0112|Reproduced and unresolved. Metadata reader mismatch suspected, insufficient PT_LOAD alignment confirmed|[Compatible reader](BENCHMARK_AND_MINIFICATION_REMEDIATION.md) and [replacement matrix](V8_NATIVE_COMPATIBILITY_REPORT.md)|
|#0128|Blocked by external prerequisite|Authorized isolated client for benchmark ID|
|#0027, production|Blocked by external prerequisites|Authorized deployment, two actual devices and remote replay|
|#0032|Deferred. Legacy evidence cannot safely establish explicit intent|Provenance contract before conversion|
|#0104, #0105, #0106|Deferred source findings. Timeout classification, filtered continuation and stale grid status require distinct product behavior|[Backlog](UI_UX_REFINEMENT_BACKLOG.md), preserve restrictions|
|Native, quality and physical gates|Blocked on devices, authorized evaluation or isolated configuration|[Handoff](STAGE_V8_HANDOFF.md). No release approval|
