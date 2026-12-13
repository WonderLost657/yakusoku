# #0075 Second PostgreSQL suite failed feedback RPC after public metadata creation by legacy sync tests. Isolate databases.

- 2026-12-13T16:18:39Z `issue`: Second PostgreSQL suite failed feedback RPC after public metadata creation by legacy sync tests. Isolate databases.
- 2026-12-13T16:19:55Z `attempt`: Explicitly initialize all required taste_profiles fields for pre-existing tables with ORM client defaults. (worked)
- 2026-12-13T16:20:01Z `fix`: Feedback RPC suite passed 10/10 against the same ORM-created PostgreSQL schema after explicit INSERT values. Reapply function on deployment.
