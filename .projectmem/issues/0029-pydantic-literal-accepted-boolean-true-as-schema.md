# #0029 Pydantic Literal accepted boolean true as schemaVersion 1 in account sync

- 2026-12-10T21:05:31Z `issue`: Pydantic Literal accepted boolean true as schemaVersion 1 in account sync [backend/app/api/v1/account_sync.py]
- 2026-12-10T21:05:33Z `attempt`: Use strict bounded integer schema versions and add malformed boolean request test. (partial)
- 2026-12-10T21:05:39Z `fix`: Strict integer schema rejects boolean true; malformed-request test passes.
