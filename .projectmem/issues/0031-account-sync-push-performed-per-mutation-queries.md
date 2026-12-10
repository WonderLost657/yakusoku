# #0031 Account sync push performed per-mutation queries and flushes, limiting initial restore throughput

- 2026-12-10T21:09:17Z `issue`: Account sync push performed per-mutation queries and flushes, limiting initial restore throughput [backend/app/api/v1/account_sync.py]
- 2026-12-10T21:09:20Z `attempt`: Bulk-prefetched operations and records, grouped relevant fences, updated in-memory batch state, and committed once. (partial)
- 2026-12-10T22:37:35Z `fix`: Push bulk-prefetches operation acks and target rows, fences once and commits once; backend slice passes and the 100k-record restore benchmark completes. [backend/app/api/v1/account_sync.py]
