# V5H · verification at 018c547e2

|Fresh selection|Passed|Failed|Skipped|
|---|---:|---:|---:|
|App debug unit, 41 suites|234|0|0|
|Domain debug unit, 16 suites|160|0|0|
|Historical and host comparison, 6 suites|8|0|0|
|Python unittest|8|0|0|
|Rust release all targets|6|0|0|
|Paired Robolectric event comparison, separate run|1|0|0|

The 40 unified exchanges matched. These are fixture comparisons, not another 40 unit tests. The [selections](STAGE_V5_HANDOFF.md) include overlapping V3/V4 checks and benchmark cases. Do not add earlier focused runs. AndroidTest Kotlin compiled. Native instrumentation did not execute.

- Strict check_upgrades.py passed anime 140–148 and manga 25–35 including historical alternatives, foreign keys, memo checks and fresh object parity (126 and 26 objects). No DDL or migration edits. #0108 stays resolved.
- Real SQLDelight Robolectric storage fixture exercised failure after chunk one, rollback, idempotent replay, changed aggregate merge and flow snapshots. YtieEngineAndStorageTest also covered saturation, retry, unclean playback recovery, recording toggles across queued IO, incognito, timeline rebuild and selective removal. AccountSyncStoreTest covered reopen, lost acknowledgements, stale echo, erase fences and disabled categories. Separate profile, local reading, recommendation, corrections, exact reuse, disposal, navigation and selector suites passed.
- EventComparisonTest compared the historical writer and current repository across 208 timed writes. Two concurrent submissions of the same 401 fresh IDs in opposite order accepted 401 total. Both databases agreed on aggregate sets and storage statistics.
- Python host files checked two connections during an uncommitted single deletion, full uncommitted deletion followed by close, reopened counts, integrity_check and foreign_key_check. Initial full-delete concurrent reader hit `database is locked` at 10k (#0124). A rollback journal can exclude readers after dirty-page spill. The revised checks separate visibility and recovery. No busy retry, WAL change or claim that large writes cannot block readers.
- Initial benchmark compilation failed on desktop management imports (#0123). Reflective instrumentation restored host measurement. No app test failure or skip in the combined selection. Catalogue N=29 warm P95 16.225 ms passed unchanged. One run cannot resolve #0083.
- Not an exhaustive race matrix. Android process kill, live account switches during pending IO, every consent/deletion interleaving, physical upgrades and minified runtime remain outside host proof. No private histories, network benchmark or live account changes. See [physical gates](STAGE_V5_HANDOFF.md#physical-acceptance-outstanding).
