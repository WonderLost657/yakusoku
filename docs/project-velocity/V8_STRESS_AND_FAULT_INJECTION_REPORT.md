# V8H stress and fault injection

The [regression selection](V8_REGRESSION_REPORT.md) uses disposable JVM fixtures. Counts below describe scenarios inside the selection.

|Boundary|Stimulus and assertion|
|---|---|
|UpdateFailureTest|100 rounds each with cancelled child reporting IO, standalone cancellation and active IO control. Only 100 active reports. No arbitrary delays.|
|MangaReaderStageM3Test|Source IO failure, stale loader plus failed lookup, replacement, cancellation, then 32 callers sharing one deferred page list. Queue contains one retry loader. Require Wait after cancellation, no stale assignment and one retained success.|
|PlayerFileCopyTest|Successful copy, failed write and target open failure. Verify byte transfer where successful and closure of each opened stream.|
|MetadataCacheInterceptorVerificationTest|Synthetic DNS and timeout followed by cancellation, 429 and 503. One network attempt, cache-only fallback for IO, no HTTP retry amplification.|
|ExtensionResponseFailureTest and AnilistQueueTest|Malformed host response, empty list, partial results, failed remote acknowledgement, throttling and queue recreation. Preserve available alternatives and pending operations.|
|YtieEngineAndStorageTest, TasteFusionIntegrationAndBenchmarkTest|Rollback and replay, unclean session recovery, revocation while queued, selective deletion, cache invalidation and time-dependent rebuild.|
|VelocityFallbackTest|Unavailable or incompatible native initialization, cancellation and obsolete owner results. Retain Kotlin fallback and discard stale results.|

No real user profiles, live credentials or deployment. These checks do not force Android process crashes, prove decoder or MPV recovery, cover every partial database commit or exercise physical profile changes. Use the [device protocol](STAGE_V8_HANDOFF.md).
