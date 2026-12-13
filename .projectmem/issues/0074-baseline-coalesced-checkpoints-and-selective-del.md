# #0074 Baseline coalesced checkpoints and selective delete failed in YtieEngineAndStorageTest

- 2026-12-13T16:18:15Z `issue`: Baseline coalesced checkpoints and selective delete failed in YtieEngineAndStorageTest
- 2026-12-13T16:33:41Z `attempt`: Always acquire playbackPersistMutex before checking pending writes so flush waits for an already-dequeued record. (worked)
- 2026-12-13T16:33:48Z `fix`: Baseline expected 40000 but read 0. Five repeated coalescing and selective deletion checks passed after synchronization.
