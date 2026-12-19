# V5 · Data Processing and Storage Optimization

Started on clean main fd4618af6. Kotlin and SQLDelight remain authoritative. No schema, native library, navigation, consent, recording, model, cloud or backend changes.

|Checkpoint|Evidence|
|---|---|
|A 3ff4e91c9|[Audit and initial measurements](V5_DATA_PROCESSING_AUDIT.md)|
|B ac838837a|[Consistent storage snapshot](DATABASE_QUERY_OPTIMIZATION_REPORT.md)|
|C e16941d43|[Retained bounds and ordered history](STATISTICS_AND_HISTORY_OPTIMIZATION.md)|
|D bf1503737|[Conservative provider matching](CANONICAL_IDENTITY_OPTIMIZATION.md)|
|E 812446a41|[Bounded aggregate reads](EVENT_BATCH_PROCESSING_CONTRACT.md)|
|F 8c1638cad|[Settings collection](CACHE_AND_REACTIVE_FLOW_OPTIMIZATION.md)|
|G|[Keep Kotlin and SQLite](V5_NATIVE_ACCELERATION_EVALUATION.md) and [paired costs](V5_PERFORMANCE_COMPARISON.md)|
|H 018c547e2|[Regression and recovery](V5_DATA_INTEGRITY_REPORT.md)|
|I|[Reproduction, rollback and pending acceptance](STAGE_V5_HANDOFF.md)|

## Signed debug artifact

Source 018c547e257196f68f82a8229df400a772f2fed3. [ARM64 split](../../app/build/outputs/apk/debug/app-arm64-v8a-debug.apk) is local ignored build output. Package xyz.jmir.tachiyomi.mi.dev, 0.18.2.1-8466, code 132, arm64-v8a only. 100,854,722 bytes, delta zero vs verified 8457.

- SHA-256 `856baa2a9a1f85989d58e416577ac846e5bd20edd235099f6d284b261ec9253b`
- APK v2 verified with one Android Debug signer. Certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee` matches 8457.
- aapt, unzip -t and zipalign -c -P 16 -v 4 passed. DEX contains 018c547e2, storageSnapshot, getCanonicalPage, getBatchAggregates, first_event, editionPatterns and settings controls. DEX excludes VelocityIdentityTest, EventComparisonTest and OriginalWriter. Archive checks found no JSONL, Python files or fixture databases.
- All 22 AArch64 libraries match V4 byte-for-byte. readelf dependencies resolve to packaged names or Android system libraries. Six inherited LOAD alignments below 16 KiB remain #0112. ZIP alignment cannot establish ELF or runtime acceptance. D8 metadata warnings reproduced (#0084).

No push or deployment. [Open release gates](../design/cinematic-noir-evolution/RELEASE_ISSUES.md) remain. No V6 implementation.
