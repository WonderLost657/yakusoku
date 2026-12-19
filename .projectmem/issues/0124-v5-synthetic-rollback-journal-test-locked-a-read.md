# #0124 V5 synthetic rollback-journal test locked a reader behind full deletion at 10k rows. Test simultaneous read with bounded write and full deletion recovery separately.

- 2026-12-19T02:19:38Z `issue`: V5 synthetic rollback-journal test locked a reader behind full deletion at 10k rows. Test simultaneous read with bounded write and full deletion recovery separately.
- 2026-12-19T02:20:26Z `attempt`: Separate one-row concurrent visibility from large uncommitted deletion and verify rollback after reopen across four scales. (worked)
- 2026-12-19T02:20:31Z `fix`: ytie/storage.py passed all scales through 200k events with concurrent read, rollback, reopen, integrity and foreign keys. Bulk rollback-journal lock contention remains possible.
