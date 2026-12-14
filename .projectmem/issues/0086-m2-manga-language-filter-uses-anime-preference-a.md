# #0086 M2 manga language filter uses anime preference and update workers can resolve stubs before lazy discovery.

- 2026-12-14T07:54:03Z `issue`: M2 manga language filter uses anime preference and update workers can resolve stubs before lazy discovery.
- 2026-12-14T07:54:26Z `attempt`: Moved manga language consumers to mangaLanguages and gated both manga update workers on profile ownership and source readiness. Verification pending. (partial)
- 2026-12-14T08:55:00Z `fix`: Fixed getNameForMangaInfo() mangaLanguages() lookup and verified all 471 M2 tests.
