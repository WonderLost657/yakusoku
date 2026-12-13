# #0077 Public FastAPI health probe returns raw database exception strings to unauthenticated clients.

- 2026-12-13T16:25:38Z `issue`: Public FastAPI health probe returns raw database exception strings to unauthenticated clients.
- 2026-12-13T16:30:48Z `attempt`: Return disconnected on database failures in health and readiness endpoints. Regression probes passed. (worked)
- 2026-12-13T16:30:54Z `fix`: Verified both 503 probes omit private exception details in 140/140 backend tests.
