# #0026 Shared custom image caches keyed by row ID leak covers and backgrounds across local profile databases

- 2026-12-10T21:03:13Z `issue`: Shared custom image caches keyed by row ID leak covers and backgrounds across local profile databases [app/src/main/java/eu/kanade/tachiyomi/data/cache/AnimeCoverCache.kt:50]
- 2026-12-10T21:04:30Z `attempt`: Scoped custom cover and background directories by frozen profile while preserving legacy paths; Coil cache isolation and Android verification remain. (partial)
- 2026-12-10T22:37:35Z `fix`: Coil disk cache keys by frozen slot and custom cover/background/cache paths are profile-scoped; ProfileImageCacheTest passes same-id isolation across profiles. [app/src/main/java/eu/kanade/tachiyomi/data/cache/AnimeCoverCache.kt]
