# #0108 Schema 34 clean mangas/chapters memo defaults to TEXT '{}', migration 33.sqm to BLOB x'7b7d'. Strict schema parity fails. Reopen and explicit bindings separate from default storage.

- 2026-12-17T20:35:35Z `issue`: Schema 34 clean mangas/chapters memo defaults to TEXT '{}', migration 33.sqm to BLOB x'7b7d'. Strict schema parity fails. Reopen and explicit bindings separate from default storage. [data/src/main/sqldelight/migrations/33.sqm:1]
- 2026-12-17T20:49:59Z `attempt`: Direct DEFAULT x'7b7d' in .sq fails :data:generateDebugDatabaseInterface (SQLDelight parser). (failed)
- 2026-12-17T20:51:49Z `attempt`: Schema 35 uses CAST BLOB and transactionally stages dependent rows. Strict Python upgrade checker passes 24–35 and clean 34. (partial)
- 2026-12-17T20:52:01Z `attempt`: Generated migration expands mangas_categories.* to include legacy last_modified_at absent on clean 34. Raw SQL pass insufficient. (failed)
- 2026-12-17T20:57:57Z `attempt`: Rebuilt category relation using NATURAL LEFT JOIN default. Strict checker and extracted generated SQL in transactions pass both 34 layouts through 35. (worked)
- 2026-12-17T21:02:47Z `attempt`: Robolectric both-layout fixture failed getBlob memo comparison at MangaRestorationTest:273. Investigate old TEXT storage on framework. (failed)
- 2026-12-17T21:09:27Z `attempt`: Convert staged TEXT memos to BLOB. Strict checker, transactional generated SQL replay and 17/17 MangaRestorationTest and MangaExtensionTest pass. (worked)
- 2026-12-17T21:09:32Z `fix`: Schema 35 reconciles both memo defaults, old TEXT blob reads and legacy category timestamps. Strict manga 24–35, clean 34–35 and anime 139–148 pass without manga exceptions. Generated driver upgrade, reopen, backup and extension tests 17/17 pass.
