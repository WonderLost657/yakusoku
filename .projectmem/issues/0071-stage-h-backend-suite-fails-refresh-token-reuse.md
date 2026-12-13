# #0071 Stage H backend suite fails refresh token reuse detection and family revocation

- 2026-12-13T16:13:56Z `issue`: Stage H backend suite fails refresh token reuse detection and family revocation
- 2026-12-13T16:15:13Z `attempt`: Use pytest db_session for stale refresh update to avoid a second tests.conftest database. Focused suite passed. (worked)
- 2026-12-13T16:15:20Z `fix`: Shared db_session exercises the same user_sessions table as the client. Concurrency and recommendation tests passed 14/14.
