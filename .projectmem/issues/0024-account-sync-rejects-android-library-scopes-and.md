# #0024 Account sync rejects Android library scopes and omits schemaVersion in push acknowledgements

- 2026-12-10T20:56:32Z `issue`: Account sync rejects Android library scopes and omits schemaVersion in push acknowledgements [backend/app/api/v1/account_sync.py]
- 2026-12-10T20:57:10Z `attempt`: Allowed library and membership scopes, returned schemaVersion in push, and accepted current erase fences for unseen keys. (worked)
- 2026-12-10T20:57:15Z `fix`: Scope and acknowledgement contract updated; account sync SQLite and PostgreSQL tests pass.
