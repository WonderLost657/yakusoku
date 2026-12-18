# #0114 V3 app regression YtieEngineAndStorageTest.kt:679 disabling recording and clearing data failed under combined run. Inspect deletion assertion and isolate.

- 2026-12-18T07:18:50Z `issue`: V3 app regression YtieEngineAndStorageTest.kt:679 disabling recording and clearing data failed under combined run. Inspect deletion assertion and isolate.
- 2026-12-18T07:22:14Z `attempt`: Rechecked deletionEpoch and recording after IO dispatch and epoch inside retry lock. Added deterministic off/on dispatch regression. First failure was eventCount 1 at line 711. (partial)
- 2026-12-18T07:31:01Z `attempt`: Added dispatch-time epoch and consent checks. Original line 711 and queued IO off/on regression both passed in the combined app rerun. (worked)
- 2026-12-18T07:31:10Z `fix`: Pending event writes and checkpoints now recheck after IO dispatch. Queued IO off/on test and disabling recording test passed. Does not cancel transactions already entered.
