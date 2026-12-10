# #0030 YTIE canonical keys can fall back to device-local row IDs and must not enter cloud journal

- 2026-12-10T21:06:20Z `issue`: YTIE canonical keys can fall back to device-local row IDs and must not enter cloud journal [app/src/main/java/eu/kanade/tachiyomi/data/accountsync/YtieSessionSyncProjection.kt]
- 2026-12-10T21:06:48Z `attempt`: Restrict synchronized anime, episode and edition keys to portable anilist/provider hashes and known edition formats. (partial)
- 2026-12-10T21:07:05Z `fix`: Portable-identity validator rejects local_episode keys; YTIE schema tests pass. Client projection remains disabled pending Android verification.
