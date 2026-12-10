# #0023 Journal payload schemas are unspecified; arbitrary JSON can bypass search redaction and contain sensitive data

- 2026-12-10T20:54:08Z `issue`: Journal payload schemas are unspecified; arbitrary JSON can bypass search redaction and contain sensitive data [backend/app/api/v1/account_sync.py]
- 2026-12-10T20:55:52Z `attempt`: Restricted writes to strict library, category, membership, progress, history and settings payload schemas; disabled unreviewed entities. [backend/app/api/v1/account_sync.py] (partial)
- 2026-12-10T22:37:35Z `fix`: Enforced strict typed payload schemas for library, category, membership, progress, history, YTIE session and timeline; unreviewed behaviour, raw-search, evaluation and derived entities remain rejected. Backend slice passes 13 tests. [backend/app/api/v1/account_sync.py]
