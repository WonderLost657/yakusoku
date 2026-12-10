# #0027 YTIE account sync requires verified transaction-level reconstruction and separately gated timeline payloads before enablement

- 2026-12-10T21:04:13Z `issue`: YTIE account sync requires verified transaction-level reconstruction and separately gated timeline payloads before enablement [app/src/main/java/eu/kanade/tachiyomi/data/accountsync/YtieSessionSyncProjection.kt]
- 2026-12-10T21:04:17Z `attempt`: Drafted bounded session and timeline projections, transaction reconstruction, and fixtures; both entities remain disabled pending Android verification. (partial)
- 2026-12-10T22:37:40Z `attempt`: Typed portable session/timeline wire models, history+timeline gating and transaction reconstruction verified by focused unit test; two-device restore on Android still outstanding. [app/src/test/java/eu/kanade/tachiyomi/data/accountsync/YtieSessionSyncProjectionTest.kt] (partial)
