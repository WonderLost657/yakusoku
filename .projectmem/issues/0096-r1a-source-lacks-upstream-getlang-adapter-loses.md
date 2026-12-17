# #0096 R1A Source lacks upstream getLang, adapter loses language, and 1.6 memo does not survive database mapping.

- 2026-12-17T07:40:33Z `issue`: R1A Source lacks upstream getLang, adapter loses language, and 1.6 memo does not survive database mapping.
- 2026-12-17T07:43:28Z `attempt`: Ported upstream source language and memo mappings with SQLDelight 33 to 34 migration. Testing migration and reopen. (partial)
- 2026-12-17T07:44:55Z `attempt`: SQLDelight interface generation failed after memo migration. Checking first parser diagnostic. (failed)
- 2026-12-17T07:51:51Z `attempt`: SQLDelight generation passed using upstream schema defaults. Compilation exposed backup mapper and restore calls requiring memo. (failed)
- 2026-12-17T07:59:09Z `attempt`: Production Kotlin compiled. Direct SQL insert fixtures for M3–M5 need the new memo parameter. (partial)
- 2026-12-17T08:06:53Z `fix`: Source.lang, schema 34 memo mapping, backup and reader updates compile. MangaExtensionTest 9/9 and MangaRestorationTest 6/6 passed including migration/reopen.
