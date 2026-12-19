# #0126 Journal pool exhaustion propagates SQLAlchemy TimeoutError or becomes 401 during legacy journal authentication

- 2026-12-19T03:10:10Z `issue`: Journal pool exhaustion propagates SQLAlchemy TimeoutError or becomes 401 during legacy journal authentication
- 2026-12-19T03:10:29Z `attempt`: Propagate pool timeout past credential checks and return 503 from get_db. Real one-slot pool test passed. (worked)
- 2026-12-19T03:10:33Z `fix`: test_pool_backpressure_cancellation_and_reconnect passed after SQL timeout, connection termination and cancellation with zero checked-out connections.
