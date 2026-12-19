# #0125 Legacy SyncService.push_changes uses 407 driver calls for 200 library and 200 progress keys under one lock

- 2026-12-19T03:06:13Z `issue`: Legacy SyncService.push_changes uses 407 driver calls for 200 library and 200 progress keys under one lock
- 2026-12-19T03:07:57Z `attempt`: Prefetch legacy keys under transaction lock in groups of 200. test_sync_stream confirms 4 reads for 201 distinct keys per type. (worked)
- 2026-12-19T03:08:01Z `fix`: Owner-scoped batched reads preserve request order and pending rows. All 10 test_sync*.py tests passed including PostgreSQL.
