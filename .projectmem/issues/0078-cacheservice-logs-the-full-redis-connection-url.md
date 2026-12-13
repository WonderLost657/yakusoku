# #0078 CacheService logs the full Redis connection URL, which can include credentials.

- 2026-12-13T16:25:52Z `issue`: CacheService logs the full Redis connection URL, which can include credentials.
- 2026-12-13T16:31:04Z `attempt`: Removed Redis URL and cache keys from logs, retained exception types only. Redis tests passed. (worked)
- 2026-12-13T16:31:10Z `fix`: CacheService logger inspection and full backend tests confirm URL removed and Redis functionality retained.
